// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.TaskCompletion;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import dev.averagewebdev.ccrhino.core.kernel.Watchdog;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 18.2: GraalJS runs every process as a context of its own on a virtual thread, as a process of the kernel. The
 * machine is driven event by event like a computer: game ticks fire the timers, a {@code cc:js-tick} continues work
 * left over.
 */
class GraalJSProcessTest {
    private final JSMachineBuilder.Recorder rec = new JSMachineBuilder.Recorder();
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();
    private final Map<Integer, Long> timers = new HashMap<>();
    private final MemoryMount mount = new MemoryMount();
    private final List<String> output = Collections.synchronizedList(new ArrayList<>());
    private final Kernel kernel = new Kernel();
    private int nextTimer = 1;
    private long now = 0;
    private @Nullable IMachine machine;

    private final MachineTimers clock = new MachineTimers() {
        @Override
        public synchronized Started start(long ticks) {
            var id = nextTimer++;
            timers.put(id, now + ticks);
            return new Started(id, now + ticks);
        }

        @Override
        public synchronized void cancel(int id) {
            timers.remove(id);
        }
    };

    /** A native stream (for {@code internal/kernel.setOutput} / spawn's stdout) collecting what is written. */
    private final IComputerAPI sink = new IComputerAPI() {
        @Override
        public String[] getNames() {
            return new String[0];
        }
    };

    private static Object[] event(String name, @Nullable Object... args) {
        var out = new Object[args.length + 1];
        out[0] = name;
        System.arraycopy(args, 0, out, 1, args.length);
        return out;
    }

    /** A module whose {@code wait(id)} parks until {@code task_complete} fires for {@code id}. */
    private static Map<String, ApiMethod> tasks() {
        return Map.of("wait", (target, context, args) -> TaskCompletion.await(args.getLong(0)));
    }

    private JSMachineBuilder builder(String bios) throws Exception {
        return new JSMachineBuilder()
            .kernel(kernel)
            .fileSystem(new FileSystem("hdd", mount))
            .api(rec, rec.methods())
            .api("t", tasks())
            .api(sink, Map.of("write", (target, context, args) -> {
                output.add(args.getString(0));
                return MethodResult.of(true);
            }))
            .api("test", Map.of(
                "sink", (target, context, args) -> MethodResult.of(sink),
                "echo", (target, context, args) -> MethodResult.of(args.get(0)),
                "fail", (target, context, args) -> {
                    throw new ScriptException("Nope", Map.of("code", "ENOPE"));
                },
                "bug", (target, context, args) -> {
                    throw new IllegalStateException("secret java detail");
                },
                "call", (target, context, args) -> {
                    // Call a JS function back from Java (JS → host → JS → …).
                    var fn = java.util.Objects.requireNonNull(args.get(0));
                    org.graalvm.polyglot.Value result;
                    try {
                        var value = fn.getClass().getDeclaredMethod("value");
                        value.setAccessible(true);
                        result = ((org.graalvm.polyglot.Value) value.invoke(fn)).execute();
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                    return MethodResult.of(result.isNumber() ? result.asLong() : null);
                }
            ))
            .timers(clock)
            .scheduleTick(() -> queue.add(event("cc:js-tick")))
            .bios(bios);
    }

    private void boot(String bios) throws Exception {
        boot(builder(bios));
    }

    private void boot(JSMachineBuilder builder) throws Exception {
        machine = builder.buildGraal();
        deliver(null);
    }

    private MachineResult deliver(Object @Nullable [] event) {
        var machine = java.util.Objects.requireNonNull(this.machine);
        var result = event == null ? machine.handleEvent(null, null)
            : machine.handleEvent((String) event[0], java.util.Arrays.copyOfRange(event, 1, event.length));
        assertFalse(result.isError(), "the machine failed: " + result.getMessage());
        return result;
    }

    /** Deliver queued events and advance the game until {@code ticks} have passed. */
    private void run(int ticks) {
        for (var i = 0; i <= ticks; i++) {
            Object[] next;
            while ((next = queue.poll()) != null) deliver(next);
            if (i == ticks) break;
            now++;
            List<Integer> due;
            synchronized (clock) {
                due = timers.entrySet().stream().filter(e -> e.getValue() <= now).map(Map.Entry::getKey).sorted().toList();
                due.forEach(timers::remove);
            }
            for (var id : due) deliver(event("timer", id));
        }
    }

    /** Deliver cc:js-ticks until {@code condition} holds (for work on other threads, such as an interrupt). */
    private void until(java.util.function.BooleanSupplier condition, String what) throws InterruptedException {
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out waiting for " + what + "; recorded " + rec.values);
            deliver(event("cc:js-tick"));
            run(0);
            Thread.sleep(5);
        }
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    // ── The bios ────────────────────────────────────────────────────────────────────

    @Test
    void bios_runs_as_the_root_process_without_host_globals() throws Exception {
        boot("""
            const probe = require('probe');
            probe.record(1 + 1);
            for (const name of ['Java', 'Graal', 'Polyglot', 'print', 'load', 'Packages', 'java']) probe.record(typeof globalThis[name]);
            probe.record(typeof require('probe').record);
            probe.record(new Date(0).getTimezoneOffset());
            """);
        assertEquals(List.of(2L, "undefined", "undefined", "undefined", "undefined", "undefined", "undefined", "undefined", "function", 0L), rec.values);
    }

    @Test
    void an_uncaught_error_in_the_bios_stops_the_computer() throws Exception {
        machine = builder("throw new Error('bios broke');").buildGraal();
        var result = machine.handleEvent(null, null);
        assertTrue(result.isError(), "the bios failing must stop the computer");
        assertTrue(String.valueOf(result.getMessage()).contains("bios broke"), result.getMessage());
    }

    // ── The host bridge ─────────────────────────────────────────────────────────────

    @Test
    void a_blocking_call_parks_until_its_event_and_returns_the_result() throws Exception {
        boot("""
            const probe = require('probe');
            probe.record('before');
            probe.record(require('t').wait(7));
            """);
        assertEquals(List.of("before"), rec.values);
        deliver(event("task_complete", 8L, true, "other"));
        assertEquals(List.of("before"), rec.values, "another task must not wake the call");
        deliver(event("task_complete", 7L, true, "done"));
        assertEquals(List.of("before", "done"), rec.values);
    }

    @Test
    void a_failed_blocking_call_throws_at_its_call_site() throws Exception {
        boot("""
            const probe = require('probe');
            try { require('t').wait(7); } catch (e) { probe.record(e instanceof Error); probe.record(e.message); }
            """);
        deliver(event("task_complete", 7L, false, "boom"));
        assertEquals(List.of(true, "boom"), rec.values);
    }

    @Test
    void blocking_calls_work_inside_callbacks_and_async_functions() throws Exception {
        boot("""
            const probe = require('probe');
            const t = require('t');
            [1].forEach(() => probe.record('forEach ' + t.wait(1)));
            (async () => { await null; probe.record('async ' + t.wait(2)); })();
            """);
        deliver(event("task_complete", 1L, true, "a"));
        deliver(event("task_complete", 2L, true, "b"));
        assertEquals(List.of("forEach a", "async b"), rec.values);
    }

    @Test
    void the_promises_flavour_returns_promises() throws Exception {
        boot("""
            const probe = require('probe');
            const p = require('t/promises').wait(7);
            probe.record(p instanceof Promise);
            p.then(v => probe.record('resolved ' + v));
            require('t/promises').wait(8).catch(e => probe.record('rejected ' + e.message));
            """);
        assertEquals(List.of(true), rec.values);
        deliver(event("task_complete", 7L, true, "x"));
        deliver(event("task_complete", 8L, false, "no"));
        assertEquals(List.of(true, "resolved x", "rejected no"), rec.values);
    }

    @Test
    void host_errors_become_js_errors_without_java_details() throws Exception {
        boot("""
            const probe = require('probe');
            const test = require('test');
            try { test.fail(); } catch (e) { probe.record(e.message + ' ' + e.code); }
            try { test.bug(); } catch (e) { probe.record(e.message); probe.record(String(e.stack).includes('java')); }
            try { new test.echo(); } catch (e) { probe.record(e instanceof TypeError); }
            probe.record(typeof Object.getPrototypeOf(test.echo));
            """);
        assertEquals(List.of("Nope ENOPE", "Internal error in native method", false, true, "function"), rec.values);
    }

    @Test
    void values_convert_like_on_rhino() throws Exception {
        boot("""
            const probe = require('probe');
            const echo = require('test').echo;
            const bytes = echo(new Uint8Array([1, 2, 255]));
            probe.record(bytes instanceof Uint8Array ? Array.from(bytes).join(',') : 'no');
            probe.record(Array.from(echo(new Uint16Array([258]))).join(','));
            const arr = echo([1, , 3]);
            probe.record(arr.length + ' ' + (1 in arr) + ' ' + arr[2]);
            probe.record(JSON.stringify(echo({ a: 1.5, b: 'x', c: [true], get d() { return 1; } })));
            const cyclic = {}; cyclic.self = cyclic;
            try { echo(cyclic); } catch (e) { probe.record(e.message); }
            probe.record(echo(undefined) === null);
            """);
        assertEquals(List.of("1,2,255", "2,1", "3 false 3", "{\"a\":1.5,\"b\":\"x\",\"c\":[true]}",
            "Cannot serialise recursive object", true), rec.values);
    }

    @Test
    void nested_host_calls_are_limited() throws Exception {
        boot("""
            const probe = require('probe');
            const call = require('test').call;
            let depth = 0;
            const down = () => { depth++; return call(down); };
            try { down(); } catch (e) { probe.record(e instanceof RangeError); }
            probe.record(depth > 10 && depth <= 65);
            """);
        assertEquals(List.of(true, true), rec.values);
    }

    // ── The loop ────────────────────────────────────────────────────────────────────

    @Test
    void timers_immediates_and_microtasks_run_in_node_order() throws Exception {
        boot("""
            const probe = require('probe');
            setTimeout(() => probe.record('timeout 2'), 100);
            setTimeout(() => probe.record('timeout 1'), 50);
            setImmediate(() => probe.record('immediate'));
            Promise.resolve().then(() => probe.record('promise'));
            queueMicrotask(() => probe.record('microtask'));
            const interval = setInterval(() => { probe.record('interval'); clearInterval(interval); }, 50);
            probe.record('sync');
            """);
        run(3);
        assertEquals(List.of("sync", "promise", "microtask", "immediate", "timeout 1", "interval", "timeout 2"), rec.values);
    }

    @Test
    void native_events_reach_listeners() throws Exception {
        boot("""
            const probe = require('probe');
            const events = require('internal/events');
            events.on('redstone', side => probe.record('redstone ' + side));
            events.once('redstone', () => probe.record('once'));
            """);
        deliver(event("redstone", "left"));
        deliver(event("redstone", "right"));
        assertEquals(List.of("redstone left", "once", "redstone right"), rec.values);
    }

    // ── Processes ───────────────────────────────────────────────────────────────────

    private static final String SPAWN = """
        const probe = require('probe');
        const kernel = require('internal/kernel');
        const run = (program, options) => {
            const pid = kernel.spawn(Object.assign({ program }, options));
            require('internal/kernel/promises').waitpid(pid).then(s => probe.record('exit ' + s.code + (s.signal ? ' ' + s.signal : '')));
            return pid;
        };
        """;

    @Test
    void a_spawned_program_runs_as_a_process_and_its_parent_learns_the_exit_code() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            probe.record('child ' + process.pid + ' of ' + process.ppid + ' ' + process.argv.join(' '));
            process.exitCode = 3;
            """);
        boot(SPAWN + "run('/child.js', { argv: ['child', 'a'] });");
        run(1);
        assertEquals(List.of("child 1 of 0 child a", "exit 3"), rec.values);
    }

    @Test
    void a_process_has_its_own_globals() throws Exception {
        mount.addFile("child.js", "require('probe').record(typeof globalThis.leaked);");
        boot(SPAWN + "globalThis.leaked = 1; run('/child.js');");
        run(1);
        assertEquals(List.of("undefined", "exit 0"), rec.values);
    }

    @Test
    void a_process_stays_alive_while_it_has_ref_d_work() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            setTimeout(() => probe.record('late'), 150);
            setTimeout(() => probe.record('never'), 500).unref();
            """);
        boot(SPAWN + "run('/child.js');");
        run(2);
        assertEquals(List.of(), rec.values);
        run(2);
        assertEquals(List.of("late", "exit 0"), rec.values);
    }

    @Test
    void process_exit_runs_the_exit_listeners_and_ends_at_once() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            process.on('exit', code => probe.record('exit listener ' + code));
            try { process.exit(5); } finally { probe.record('finally must not run'); }
            """);
        boot(SPAWN + "run('/child.js');");
        run(1);
        assertEquals(List.of("exit listener 5", "exit 5"), rec.values);
    }

    @Test
    void an_uncaught_error_ends_the_process_with_code_1_and_the_error_on_its_stderr() throws Exception {
        mount.addFile("child.js", "process.on('exit', c => require('probe').record('listener ' + c)); null.boom;");
        boot(SPAWN + "run('/child.js', { stderr: require('test').sink() });");
        run(1);
        assertEquals(List.of("listener 1", "exit 1"), rec.values);
        assertTrue(String.join("", output).contains("TypeError"), "stderr: " + output);
    }

    @Test
    void an_unhandled_rejection_ends_the_process() throws Exception {
        mount.addFile("child.js", """
            Promise.reject(new Error('nobody listens'));
            setTimeout(() => require('probe').record('never'), 100);
            """);
        boot(SPAWN + "run('/child.js', { stderr: require('test').sink() });");
        run(3);
        assertEquals(List.of("exit 1"), rec.values);
        assertTrue(String.join("", output).contains("nobody listens"), "stderr: " + output);
    }

    @Test
    void an_async_main_s_rejection_is_the_program_s_error() throws Exception {
        mount.addFile("child.js", "exports.main = async () => { await null; throw new Error('async fail'); };");
        boot(SPAWN + "run('/child.js', { stderr: require('test').sink() });");
        run(1);
        assertEquals(List.of("exit 1"), rec.values);
        assertTrue(String.join("", output).contains("async fail"), "stderr: " + output);
    }

    @Test
    void sigterm_ends_a_parked_process_after_its_exit_listeners() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            process.on('exit', code => probe.record('listener ' + code));
            try { require('t').wait(99); } finally { probe.record('finally'); }
            """);
        boot(SPAWN + "const pid = run('/child.js'); require('internal/events').on('go', () => kernel.kill(pid, 'SIGTERM'));");
        run(1);
        deliver(event("go"));
        until(() -> rec.values.contains("exit 143 SIGTERM"), "the child to end");
        assertEquals(List.of("listener 143", "exit 143 SIGTERM"), rec.values);
    }

    @Test
    void sigint_interrupts_a_busy_process() throws Exception {
        mount.addFile("child.js", "require('probe').record('spinning'); for (;;) {}");
        boot(SPAWN + "run('/child.js');");
        until(() -> rec.values.contains("spinning"), "the child to spin");
        // As Ctrl+C does: the spinning child holds the computer's permit, so no other process could send it.
        kernel.kill(1, Signal.SIGINT);
        until(() -> rec.values.contains("exit 130 SIGINT"), "the child to end");
    }

    @Test
    void a_process_may_catch_signals() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            process.on('SIGUSR1', name => { probe.record('got ' + name); process.exit(0); });
            setInterval(() => {}, 1000);
            """);
        boot(SPAWN + "const pid = run('/child.js'); require('internal/events').on('go', () => kernel.kill(pid, 'SIGUSR1'));");
        run(1);
        deliver(event("go"));
        until(() -> rec.values.contains("exit 0"), "the child to end");
        assertEquals(List.of("got SIGUSR1", "exit 0"), rec.values);
    }

    @Test
    void a_process_that_kills_itself_ends_at_once() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            process.on('exit', code => probe.record('listener ' + code));
            try { process.kill(process.pid, 'SIGTERM'); } finally { probe.record('finally must not run'); }
            """);
        boot(SPAWN + "run('/child.js');");
        run(1);
        assertEquals(List.of("listener 143", "exit 143 SIGTERM"), rec.values);
    }

    @Test
    void a_stopped_process_runs_nothing_until_it_continues() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            let n = 0;
            const timer = setInterval(() => { probe.record('tick ' + ++n); if (n === 3) clearInterval(timer); }, 50);
            """);
        boot(SPAWN + """
            const pid = run('/child.js');
            const events = require('internal/events');
            events.on('stop', () => kernel.kill(pid, 'SIGSTOP'));
            events.on('cont', () => kernel.kill(pid, 'SIGCONT'));
            """);
        run(1);
        assertEquals(List.of("tick 1"), rec.values);
        deliver(event("stop"));
        run(5);
        assertEquals(List.of("tick 1"), rec.values, "a stopped process must not run");
        deliver(event("cont"));
        run(3);
        assertEquals(List.of("tick 1", "tick 2", "tick 3", "exit 0"), rec.values);
    }

    @Test
    void events_emitted_for_other_processes_are_copies() throws Exception {
        mount.addFile("child.js", """
            const events = require('internal/events');
            const value = { n: 1 };
            events.emit('custom', value);
            try { events.emit('custom', () => 1); } catch (e) { require('probe').record(e.name); }
            """);
        boot(SPAWN + """
            require('internal/events').on('custom', v => probe.record('root got ' + JSON.stringify(v)));
            run('/child.js');
            """);
        run(1);
        assertEquals(List.of("DataCloneError", "root got {\"n\":1}", "exit 0"), rec.values);
    }

    @Test
    void a_child_writes_to_the_stream_it_was_given() throws Exception {
        mount.addFile("child.js", "console.log('hello', { a: 1 }); process.stdout.write('raw');");
        boot(SPAWN + "run('/child.js', { stdout: require('test').sink() });");
        run(1);
        assertEquals(List.of("hello {\"a\":1}\n", "raw"), output);
    }

    @Test
    void modules_are_loaded_from_the_file_system() throws Exception {
        mount.addFile("lib/greet.js", "exports.greet = name => 'hi ' + name + ' from ' + __filename;");
        mount.addFile("child.js", "require('probe').record(require('./lib/greet').greet('x'));");
        boot(SPAWN + "run('/child.js');");
        run(1);
        assertEquals(List.of("hi x from /lib/greet.js", "exit 0"), rec.values);
    }

    // ── The watchdog ────────────────────────────────────────────────────────────────

    @Test
    void the_watchdog_interrupts_a_runaway_process() throws Exception {
        mount.addFile("child.js", "require('probe').record('spinning'); for (;;) {}");
        boot(SPAWN + "run('/child.js', { stderr: require('test').sink() });");
        until(() -> rec.values.contains("spinning"), "the child to spin");
        var watchdog = new Watchdog(kernel, TimeUnit.MILLISECONDS.toNanos(100), TimeUnit.SECONDS.toNanos(5));
        until(() -> {
            watchdog.check(System.nanoTime());
            return rec.values.contains("exit 1");
        }, "the watchdog to interrupt the child");
        assertTrue(String.join("", output).contains("Too long without yielding"), "stderr: " + output);
    }

    @Test
    void the_watchdog_closes_a_process_that_does_not_stop() throws Exception {
        mount.addFile("stubborn.js", """
            require('probe').record('stubborn');
            process.on('exit', () => { for (;;) {} });
            for (;;) {}
            """);
        boot(SPAWN + "run('/stubborn.js', { stderr: 'ignore' });");
        until(() -> rec.values.contains("stubborn"), "the child to spin");
        var watchdog = new Watchdog(kernel, TimeUnit.MILLISECONDS.toNanos(100), TimeUnit.MILLISECONDS.toNanos(400));
        until(() -> {
            watchdog.check(System.nanoTime());
            return rec.values.stream().anyMatch(v -> String.valueOf(v).startsWith("exit "));
        }, "the watchdog to close the child");
        assertTrue(rec.values.contains("exit 137 SIGKILL"), "recorded " + rec.values);
    }

    @Test
    void the_permit_is_free_while_processes_are_parked() throws Exception {
        boot("require('t').wait(1);");
        assertEquals(-1, kernel.permit().holder());
    }

    @Test
    void contexts_cannot_reach_the_host() throws Exception {
        boot("""
            const probe = require('probe');
            const test = require('test');
            const names = Object.getOwnPropertyNames(globalThis).filter(n => /^(Java|Polyglot|Graal|Packages|java|javax|load|print|quit|read)/.test(n));
            probe.record(names.join(','));
            probe.record(typeof test.echo.call);
            probe.record(String(Object.getPrototypeOf(test)));
            try { probe.record(String(test.echo.constructor('return this')() === globalThis)); } catch (e) { probe.record(e.name); }
            """);
        assertEquals(List.of("", "function", "[object Object]", "true"), rec.values);
    }
}
