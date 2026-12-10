// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Synchronous event delivery (Phase 13): {@code events.emit} from JS, compared with events queued on the computer,
 * which reach the listeners on a later {@link IMachine#handleEvent}.
 */
class GraalJSEventEmitTest {
    private static final String PRELUDE = """
        var events = require('internal/events');
        var probe = require('probe');
        var wait = require('wait');
        var test = require('test');
        """;

    private final AtomicInteger ticksRequested = new AtomicInteger();
    private final GraalJSMachineBuilder.Recorder rec = new GraalJSMachineBuilder.Recorder();
    /** Events "queued on the computer" by {@code test.queue}: delivered only when the test fires them. */
    private final List<String> queued = new ArrayList<>();
    private @Nullable IMachine machine;

    private final Map<String, ApiMethod> testApi = Map.of(
        "queue", (target, context, args) -> {
            queued.add(args.getString(0));
            return MethodResult.of();
        }
    );

    private static final Map<String, ApiMethod> WAIT = Map.of(
        "pull", (target, context, args) -> MethodResult.pullEvent(args.getString(0),
            event -> MethodResult.of(event.length > 1 ? event[1] : null)),
        "sleep", (target, context, args) -> MethodResult.timer(args.getInt(0))
    );

    private IMachine boot(String bios) throws IOException {
        var machine = this.machine = new GraalJSMachineBuilder()
            .api(rec, rec.methods())
            .api("wait", WAIT)
            .api("test", testApi)
            .scheduleTick(ticksRequested::incrementAndGet)
            .bios(PRELUDE + bios)
            .build();
        fire(null);
        return machine;
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private void fire(@Nullable String event, Object... args) {
        var result = machine().handleEvent(event, args);
        assertFalse(result.isError(), event + " failed: " + result.getMessage());
    }

    /** Deliver the {@code cc:js-tick}s the machine requested, as the computer would. */
    private void drainTicks() {
        var ran = 0;
        while (ticksRequested.get() > 0) {
            if (++ran > 100) throw new AssertionError("machine keeps requesting ticks");
            ticksRequested.decrementAndGet();
            fire("cc:js-tick");
        }
    }

    private IMachine machine() {
        var machine = this.machine;
        if (machine == null) throw new IllegalStateException("not booted");
        return machine;
    }

    @Test
    void emit_calls_listeners_synchronously_and_returns_whether_there_were_any() throws Exception {
        boot("""
            events.on('greet', function (a, b) { probe.record('first ' + a + ' ' + b); });
            events.once('greet', function (a) { probe.record('once ' + a); });
            probe.record('before');
            probe.record(events.emit('greet', 'x', 2));
            probe.record('after');
            probe.record(events.emit('greet', 'y', 3));
            probe.record(events.emit('nobody'));
            """);
        assertEquals(List.of(
            "before", "first x 2", "once x", true, "after", "first y 3", true, false
        ), rec.values);
    }

    @Test
    void emit_passes_arguments_unchanged() throws Exception {
        boot("""
            var obj = { n: 1 };
            var fn = function () {};
            events.on('ref', function (o, f, u) { o.n++; probe.record((o === obj) + ' ' + (f === fn) + ' ' + u); });
            events.emit('ref', obj, fn, undefined);
            probe.record('n ' + obj.n);
            """);
        assertEquals(List.of("true true undefined", "n 2"), rec.values);
    }

    @Test
    void emit_rejects_native_events() throws Exception {
        boot("""
            events.on('redstone', function () { probe.record('spoofed redstone'); });
            events.on('task_complete', function () { probe.record('spoofed task'); });
            ['redstone', 'alarm', 'timer', 'task_complete', 'terminate', 'unhandled_rejection', 'cc:js-tick'].forEach(function (name) {
                try { events.emit(name, 1, true, 'x'); probe.record('emitted ' + name); }
                catch (e) { probe.record(e.code + ': ' + e.message); }
            });
            probe.record(events.emit('my_key', 1));
            """);
        assertEquals(List.of(
            "ERR_RESERVED_EVENT: Cannot emit 'redstone': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'alarm': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'timer': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'task_complete': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'terminate': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'unhandled_rejection': it is a native event, only the computer can fire it",
            "ERR_RESERVED_EVENT: Cannot emit 'cc:js-tick': it is a native event, only the computer can fire it",
            false
        ), rec.values);
    }

    @Test
    void an_error_in_an_own_listener_is_thrown_from_emit() throws Exception {
        boot("""
            events.on('boom', function () { throw new Error('listener failed'); });
            events.on('boom', function () { probe.record('skipped'); });
            try { events.emit('boom'); } catch (e) { probe.record('caught ' + e.message); }
            """);
        assertEquals(List.of("caught listener failed"), rec.values);
    }

    private static final String BLOCKING_ERROR = "wait.pull blocks and cannot be used inside async code or callbacks "
        + "run by native code (such as Array.prototype.forEach, or a listener of another thread called by system.emit) "
        + "— use require('wait/promises') instead";

    @Test
    void an_own_listener_may_block_and_emit_returns_once_it_finished() throws Exception {
        // Like a turtle call: an I/O wait (MethodResult.pullEvent), then a timer.
        boot("""
            events.on('work', function (n) {
                probe.record('start ' + n);
                probe.record('got ' + wait.pull('x'));
                wait.sleep(3);
                probe.record('slept');
            });
            events.on('work', function () { probe.record('second listener'); });
            probe.record('emit returned ' + events.emit('work', 1));
            """);
        assertEquals(List.of("start 1"), rec.values);

        fire("x", "value");
        assertEquals(List.of("start 1", "got value"), rec.values);

        fire("timer", 3);
        assertEquals(List.of("start 1", "got value", "slept", "second listener", "emit returned true"), rec.values);
    }

    @Test
    void the_promise_flavour_emits_synchronously_and_resolves_with_the_result() throws Exception {
        boot("""
            var eventsP = require('internal/events/promises');
            events.on('p', function (v) { probe.record('listener ' + v); });
            eventsP.emit('p', 1).then(function (r) { probe.record('resolved ' + r); });
            probe.record('after emit');
            eventsP.emit('alarm').then(null, function (e) { probe.record('rejected ' + e.code); });
            """);
        drainTicks();
        assertEquals(List.of("listener 1", "after emit", "resolved true", "rejected ERR_RESERVED_EVENT"), rec.values);
    }

    @Test
    void emit_can_be_nested_and_used_from_native_callbacks() throws Exception {
        boot("""
            events.on('outer', function (n) { probe.record('outer ' + n); events.emit('inner', n); });
            events.on('inner', function (n) { probe.record('inner ' + n); });
            [1, 2].forEach(function (n) { events.emit('outer', n); });
            """);
        assertEquals(List.of("outer 1", "inner 1", "outer 2", "inner 2"), rec.values);
    }
}
