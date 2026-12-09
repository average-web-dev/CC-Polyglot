// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.CoreConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Issue #19 — a script must not be able to exhaust the server heap or the interpreter stack. Runaway recursion and
 * oversized strings fail as script errors (catchable where possible), and any {@link StackOverflowError} /
 * {@link OutOfMemoryError} that still escapes the script becomes a {@link MachineResult} error.
 * <p>
 * Both engines (Phase 18.6): Rhino sets the limits on its {@code Context} ({@code CCContextFactory.makeContext}),
 * GraalJS as context options ({@code GraalEngine.newContext}). The call depth differs: Rhino counts interpreter
 * frames ({@link CoreConfig#jsMaxStackDepth}), GraalJS is bounded by the thread's stack (a catchable
 * {@code RangeError} either way).
 */
@ParameterizedClass
@ValueSource(strings = { MachineEngines.RHINO, MachineEngines.GRAALJS })
class JSResourceLimitTest {
    @Parameter
    String engine;

    private boolean graal() {
        return MachineEngines.GRAALJS.equals(engine);
    }

    private String stackOverflow() {
        return graal() ? "Maximum call stack size exceeded" : "Exceeded maximum stack depth";
    }

    /** Run {@code bios} with a {@code probe} module, returning the boot result and the recorded values. */
    private Run run(String bios) {
        return assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
            var rec = new JSMachineBuilder.Recorder();
            var machine = new JSMachineBuilder().api(rec, rec.methods()).bios(bios).build(engine);
            try {
                return new Run(machine.handleEvent(null, null), List.copyOf(rec.values));
            } finally {
                machine.close();
            }
        });
    }

    private record Run(MachineResult result, List<Object> values) {
    }

    @Test
    void deep_recursion_is_a_catchable_error() {
        var run = run("""
            var probe = require('probe');
            function f() { f(); }
            try { f(); probe.record("no error"); } catch (e) { probe.record(String(e)); }
            """);
        assertFalse(run.result().isError(), () -> "recursion error should be catchable: " + run.result().getMessage());
        assertEquals(1, run.values().size());
        assertTrue(run.values().getFirst().toString().contains(stackOverflow()), run.values().toString());
    }

    @Test
    void the_call_depth_is_usable_and_the_process_goes_on() {
        var run = run("""
            var probe = require('probe');
            var depth = 0;
            function f() { depth++; f(); }
            try { f(); } catch (e) { probe.record(e instanceof Error); }
            probe.record(depth);
            depth = 0;
            try { f(); } catch (e) { probe.record(e instanceof Error); }
            """);
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(true, run.values().get(0));
        assertEquals(true, run.values().get(2));
        // GraalJS's interpreter reaches ~650 frames on a 1 MiB thread stack (-Xss raises it); Rhino stops at the limit.
        var depth = ((Number) run.values().get(1)).intValue();
        assertTrue(depth >= (graal() ? 300 : CoreConfig.jsMaxStackDepth - 10), "depth " + depth);
    }

    @Test
    void uncaught_deep_recursion_is_a_machine_error() {
        var run = run("function f() { f(); } f();");
        assertTrue(run.result().isError());
        assertTrue(String.valueOf(run.result().getMessage()).contains(stackOverflow()), run.result().getMessage());
    }

    @Test
    void native_recursion_stack_overflow_is_a_machine_error() {
        // Each forEach re-enters the interpreter on a fresh Java frame, so this overflows the Java stack instead.
        var run = run("function f() { [0].forEach(f); } f();");
        assertTrue(run.result().isError(), "native recursion should fail as a machine error");
    }

    @Test
    void native_recursion_is_a_catchable_error_on_graaljs() {
        assumeTrue(graal(), "Rhino overflows the Java stack here");
        var run = run(CHECK + "check(function () { function f() { [0].forEach(f); } f(); });");
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(List.of("true:" + stackOverflow()), run.values());
    }

    @Test
    void deeply_nested_source_is_a_catchable_error() {
        var run = run(CHECK + """
            check(function () { return eval('('.repeat(1e5) + '1' + ')'.repeat(1e5)); });
            check(function () { return eval('['.repeat(1e5) + ']'.repeat(1e5)); });
            check(function () { return JSON.parse('['.repeat(1e6) + ']'.repeat(1e6)); });
            probe.record('alive');
            """);
        if (!graal()) {
            // Rhino's parser recurses on the Java stack: the overflow escapes the script and stops the computer.
            assertTrue(run.result().isError(), "Rhino reports the overflow as a machine error");
            return;
        }
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        // JSON.parse has a nesting limit of its own ("Cannot parse JSON constructs nested that deep").
        assertEquals(List.of("true:" + stackOverflow(), "true:" + stackOverflow()), run.values().subList(0, 2));
        assertTrue(run.values().get(2).toString().startsWith("true:"), run.values()::toString);
        assertEquals("alive", run.values().get(3));
    }

    @Test
    void oversized_event_payload_is_a_machine_error() {
        var old = CoreConfig.jsMaxArrayBufferSize;
        CoreConfig.jsMaxArrayBufferSize = 1024;
        try {
            var result = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
                // The payload is converted for each process that listens (Phase 18.1), so there must be a listener.
                var machine = new JSMachineBuilder().bios("require('internal/events').on('big', function () {});").build(engine);
                try {
                    assertFalse(machine.handleEvent(null, null).isError(), "boot should succeed");
                    return machine.handleEvent("big", new Object[]{ new byte[2048] });
                } finally {
                    machine.close();
                }
            });
            assertTrue(result.isError(), "the machine reports the error instead of throwing");
        } finally {
            CoreConfig.jsMaxArrayBufferSize = old;
        }
    }

    @Test
    void typed_arrays_are_little_endian() {
        var run = run("""
            var probe = require('probe');
            probe.record(new Uint8Array(new Uint16Array([1]).buffer)[0]);
            """);
        assertEquals(List.of(1L), run.values().stream().map(v -> ((Number) v).longValue()).toList());
    }

    /** The string, buffer and argument limits are set on the context, see {@code CCContextFactory.makeContext}. */
    private static final String CHECK = """
        var probe = require('probe');
        function check(fn) {
            try { fn(); probe.record("no error"); }
            catch (e) { probe.record((e instanceof RangeError) + ":" + e.message); }
        }
        """;

    private static final String STRING_TOO_LONG = "true:Invalid string length";

    @Test
    void doubling_concatenation_is_a_catchable_range_error() {
        var run = run(CHECK + "check(function () { var s = 'x'; for (var i = 0; i < 40; i++) s = s + s; });");
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(List.of(STRING_TOO_LONG), run.values());
    }

    @Test
    void oversized_strings_are_catchable_range_errors() {
        var run = run(CHECK + """
            var s = 'x'.repeat(1 << 24);
            check(function () { return 'x'.repeat(1e9); });
            check(function () { return 'x'.padStart(1e9); });
            check(function () { return 'x'.padEnd(1e9, 'ab'); });
            check(function () { return s + s + s; });
            check(function () { return [s, s, s].join(''); });
            check(function () { var a = []; a.length = 1e8; return a.join('xyz'); });
            check(function () { return JSON.stringify([s, s, s]); });
            check(function () { return s.replace(/^/, "$'$'"); });
            """);
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(Collections.nCopies(8, STRING_TOO_LONG), run.values());
    }

    @Test
    void oversized_buffers_and_argument_lists_are_catchable_range_errors() {
        var run = run(CHECK + """
            check(function () { return new ArrayBuffer(2 ** 31 - 2); });
            check(function () { return new Float64Array(2 ** 27); });
            check(function () { return Math.max.apply(null, { length: 2 ** 31 - 1 }); });
            check(function () { return Reflect.apply(Math.max, null, { length: 1e9 }); });
            """);
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(4, run.values().size(), run.values()::toString);
        for (var value : run.values()) assertTrue(value.toString().startsWith("true:"), run.values()::toString);
    }

    @Test
    void the_buffer_limit_is_in_bytes_for_every_kind_of_buffer() {
        var old = CoreConfig.jsMaxArrayBufferSize;
        CoreConfig.jsMaxArrayBufferSize = 1 << 20;
        try {
            var run = run(CHECK + """
                check(function () { return new ArrayBuffer((1 << 20) + 1); });
                check(function () { return new Float64Array((1 << 17) + 1); });
                check(function () { return new Uint8Array((1 << 20) + 1); });
                check(function () { return new Uint8Array(new Array((1 << 20) + 1)); });
                probe.record(new Float64Array(1 << 17).byteLength);
                """ + (graal() ? """
                check(function () { return new ArrayBuffer(8, { maxByteLength: (1 << 20) + 1 }); });
                check(function () { var b = new ArrayBuffer(8, { maxByteLength: 1 << 20 }); b.resize((1 << 20) + 1); });
                check(function () { return new SharedArrayBuffer((1 << 20) + 1); });
                check(function () { return new ArrayBuffer(8).transfer((1 << 20) + 1); });
                """ : ""));
            assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
            assertEquals(1 << 20, ((Number) run.values().get(4)).intValue(), run.values()::toString);
            var failures = new java.util.ArrayList<>(run.values());
            failures.remove(4);
            assertEquals(graal() ? 8 : 4, failures.size(), run.values()::toString);
            for (var value : failures) assertTrue(value.toString().startsWith("true:"), run.values()::toString);
        } finally {
            CoreConfig.jsMaxArrayBufferSize = old;
        }
    }

    /** GraalJS does not check its string limit when it turns a BigInt into digits; runtime.js guards the methods. */
    @Test
    void bigint_conversions_past_the_string_limit_are_catchable_range_errors() {
        assumeTrue(graal(), "Rhino's BigInt conversions are not checked either; Rhino leaves in 18.7");
        var old = CoreConfig.jsMaxStringLength;
        CoreConfig.jsMaxStringLength = 1 << 16;
        try {
            var run = run(CHECK + """
                var big = 2n ** 400000n; // 77 371 digits in radix 36
                check(function () { return big.toString(); });
                check(function () { return big.toString(2); });
                check(function () { return (-big).toString(36); });
                check(function () { return Object(big).toString(16); });
                check(function () { return big.toLocaleString(); });
                check(function () { return (10n ** 65536n).toString(); });
                probe.record((10n ** 65535n).toString().length);
                probe.record((-(2n ** 65534n)).toString(2).length);
                probe.record((2n ** 64n).toString(16));
                probe.record((-255n).toString(2));
                probe.record(1234567n.toLocaleString());
                probe.record(`${12n}` + String(-3n));
                try { BigInt.prototype.toString.call(5); } catch (e) { probe.record(e instanceof TypeError); }
                try { 5n.toString(37); } catch (e) { probe.record(e instanceof RangeError); }
                probe.record(Object.keys(BigInt.prototype).length + BigInt.prototype.toString.length);
                """);
            assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
            assertEquals(Collections.nCopies(6, STRING_TOO_LONG), run.values().subList(0, 6), run.values()::toString);
            assertEquals(List.of(1 << 16, 1 << 16, "10000000000000000", "-11111111", "1,234,567", "12-3", true, true, 0),
                run.values().subList(6, run.values().size()).stream().map(v -> v instanceof Number n ? n.intValue() : v).toList());
        } finally {
            CoreConfig.jsMaxStringLength = old;
        }
    }

    @Test
    void spread_calls_are_limited_like_apply() {
        var run = run(CHECK + "check(function () { return Math.max.apply(null, new Array(600000)); });"
            + (graal() ? "check(function () { return Math.max(...new Array(600000)); });" : ""));
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        for (var value : run.values()) assertTrue(value.toString().startsWith("true:"), run.values()::toString);
    }

    @Test
    void repeat_and_pad_keep_standard_behaviour() {
        var run = run("""
            var probe = require('probe');
            probe.record('ab'.repeat(3));
            probe.record('ab'.repeat(0));
            probe.record('5'.padStart(3, '0'));
            probe.record('abc'.padEnd(6, '12'));
            probe.record('abc'.padStart(8, 'xy'));
            probe.record('x'.padEnd(3));
            probe.record('x'.padStart(1e9, ''));
            probe.record('long'.padStart(2));
            try { 'x'.repeat(-1); } catch (e) { probe.record(e instanceof RangeError); }
            try { String.prototype.repeat.call(undefined, 1); } catch (e) { probe.record(e instanceof TypeError); }
            probe.record(Object.keys(String.prototype).indexOf('repeat'));
            """);
        assertFalse(run.result().isError(), () -> String.valueOf(run.result().getMessage()));
        assertEquals(List.of("ababab", "", "005", "abc121", "xyxyxabc", "x  ", "x", "long", true, true, -1),
            run.values().stream().map(v -> v instanceof Number n ? n.intValue() : v).toList());
    }
}
