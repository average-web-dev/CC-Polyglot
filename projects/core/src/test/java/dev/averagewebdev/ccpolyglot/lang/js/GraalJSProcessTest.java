// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptCallback;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptTask;
import dev.averagewebdev.ccpolyglot.api.scripting.TaskCompletion;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.kernel.Watchdog;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
    private final GraalJSMachineBuilder.Recorder rec = new GraalJSMachineBuilder.Recorder();
    private final java.util.concurrent.ConcurrentLinkedDeque<Object[]> queue = new java.util.concurrent.ConcurrentLinkedDeque<>();
    private final Map<Integer, Long> timers = new HashMap<>();
    private final MemoryMount mount = new MemoryMount();
    private final List<String> output = Collections.synchronizedList(new ArrayList<>());
    private final Kernel kernel = new Kernel();
    private int nextTimer = 1;
    private volatile @Nullable Object kept;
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

    /** A native pipe (for spawn's stdout / stderr) collecting what is written to it. */
    private final PipeHandle sink = collecting(output);

    private static PipeHandle collecting(List<String> output) {
        var pipe = new Pipe();
        pipe.setSink(output::add);
        return PipeHandle.of(event -> {
        }, pipe);
    }

    /** The {@code cb} module: native code keeps the callbacks it is given (#82) and calls them later. */
    public static final class CallbackAPI implements IComputerAPI {
        final List<ScriptCallback<Object>> callbacks = Collections.synchronizedList(new ArrayList<>());

        @Override
        public String[] getNames() {
            return new String[]{ "cb" };
        }

        @ScriptFunction
        public final void later(ScriptCallback<Object> callback) {
            callbacks.add(callback);
        }
    }

    private final CallbackAPI callbacks = new CallbackAPI();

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

    private GraalJSMachineBuilder builder(String init) throws Exception {
        return new GraalJSMachineBuilder()
            .kernel(kernel)
            .fileSystem(new FileSystem("hdd", mount))
            .api(rec, rec.methods())
            .api("t", tasks())
            .api(callbacks)
            .api("test", Map.of(
                "sink", (target, context, args) -> MethodResult.of(sink),
                "echo", (target, context, args) -> MethodResult.of(args.get(0)),
                "fail", (target, context, args) -> {
                    throw new ScriptException("Nope", Map.of("code", "ENOPE"));
                },
                "bug", (target, context, args) -> {
                    throw new IllegalStateException("secret java detail");
                },
                "linkage", (target, context, args) -> {
                    throw new LinkageError("secret linkage detail");
                },
                "keep", (target, context, args) -> {
                    kept = args.get(0);
                    return MethodResult.of();
                },
                "give", (target, context, args) -> {
                    var value = java.util.Objects.requireNonNull(kept);
                    return MethodResult.of(List.of(value, ScriptObject.of(Map.of("f", value))));
                },
                "proto", (target, context, args) -> MethodResult.of(ScriptObject.of(Map.of("__proto__", Map.of("polluted", true), "x", 1))),
                "where", (target, context, args) -> MethodResult.pullEvent("go", event -> MethodResult.of(Thread.currentThread().getName())),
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
            .init(init);
    }

    private void boot(String init) throws Exception {
        boot(builder(init));
    }

    private void boot(GraalJSMachineBuilder builder) throws Exception {
        machine = builder.build();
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

    // ── The init ────────────────────────────────────────────────────────────────────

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
        machine = builder("throw new Error('init broke');").build();
        var result = machine.handleEvent(null, null);
        assertTrue(result.isError(), "the init failing must stop the computer");
        assertTrue(String.valueOf(result.getMessage()).contains("init broke"), result.getMessage());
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
    void values_convert() throws Exception {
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
        assertEquals(List.of("1,2,255", "2,1", "3 true 3", "{\"a\":1.5,\"b\":\"x\",\"c\":[true]}",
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

    /**
     * A program may change its built-ins: they are its context's own, so the ROM code of other processes (here the
     * root's) cannot be intercepted through them (#84). The process is the boundary, with rights checked in Java.
     */
    @Test
    void a_process_has_its_own_built_ins() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            Function.prototype.apply = function () { probe.record('intercepted'); };
            Array.prototype.push = function () { probe.record('intercepted'); };
            Object.prototype.polluted = true;
            """);
        boot(SPAWN + """
            const apply = Function.prototype.apply;
            const pid = kernel.spawn({ program: '/child.js' });
            require('internal/kernel/promises').waitpid(pid).then(s => {
                const list = [];
                Array.prototype.push.apply(list, [1, 2]);
                probe.record('exit ' + s.code + ': ' + list.join(',') + ' ' + (Function.prototype.apply === apply)
                    + ' ' + ({}).polluted);
            });
            """);
        run(1);
        assertEquals(List.of("exit 0: 1,2 true undefined"), rec.values);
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

    /** Call {@code action} on another thread, as native code finishing work elsewhere would. */
    private static void elsewhere(Runnable action) throws InterruptedException {
        var thread = new Thread(action, "native-worker");
        thread.start();
        thread.join();
    }

    @Test
    void a_native_callback_runs_later_in_its_process_and_keeps_it_alive() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            require('cb').later(value => probe.record('called ' + JSON.stringify(value) + ' in ' + process.pid));
            probe.record('returned');
            """);
        boot(SPAWN + "run('/child.js');");
        run(3);
        assertEquals(List.of("returned"), rec.values, "the pending callback keeps the child alive");

        var callback = callbacks.callbacks.getFirst();
        elsewhere(() -> {
            callback.call(ScriptObject.of(Map.of("a", 1)));
            callback.call("again");
        });
        until(() -> rec.values.contains("exit 0"), "the child to end");
        assertEquals(List.of("returned", "called {\"a\":1} in 1", "exit 0"), rec.values, "only the first call counts");
    }

    @Test
    void a_closed_native_callback_lets_its_process_end() throws Exception {
        mount.addFile("child.js", "require('cb').later(() => require('probe').record('called'));");
        boot(SPAWN + "run('/child.js');");
        run(2);
        assertEquals(List.of(), rec.values);

        var callback = callbacks.callbacks.getFirst();
        elsewhere(callback::close);
        until(() -> rec.values.contains("exit 0"), "the child to end");
        callback.call("late");
        run(2);
        assertEquals(List.of("exit 0"), rec.values);
    }

    @Test
    void a_native_callback_that_throws_fails_its_process() throws Exception {
        mount.addFile("child.js", "require('cb').later(() => { throw new Error('callback broke'); });");
        boot(SPAWN + "run('/child.js');");
        run(1);
        elsewhere(() -> callbacks.callbacks.getFirst().call(null));
        until(() -> rec.values.contains("exit 1"), "the child to fail");
    }

    @Test
    void a_callback_parameter_takes_only_functions() throws Exception {
        boot("""
            const probe = require('probe');
            try { require('cb').later(5); } catch (e) { probe.record(e.code + ': ' + e.message); }
            """);
        assertEquals(List.of("ERR_INVALID_ARG_TYPE: The \"callback\" argument must be of type function. Received type number (5)"), rec.values);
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
    void a_process_continued_from_outside_a_slice_runs_what_it_held_back() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            let n = 0;
            const timer = setInterval(() => { probe.record('tick ' + ++n); if (n === 2) clearInterval(timer); }, 50);
            """);
        // Nobody waits for the child: a parent's wait would ask for a slice of its own when the child continues.
        boot("require('probe').record(require('internal/kernel').spawn({ program: '/child.js' }));");
        run(1);
        var pid = ((Number) rec.values.getFirst()).intValue();
        assertEquals(List.of((long) pid, "tick 1"), rec.values);
        assertTrue(kernel.kill(pid, Signal.SIGSTOP));
        run(2);
        assertEquals(List.of((long) pid, "tick 1"), rec.values, "a stopped process must not run");
        // Continued by Java, as a runtime off the host would: only the slice it asks for runs the held-back tick.
        assertTrue(kernel.kill(pid, Signal.SIGCONT));
        run(0);
        assertEquals(List.of((long) pid, "tick 1", "tick 2"), rec.values);
    }

    @Test
    void events_no_other_process_listens_to_are_not_copied() throws Exception {
        mount.addFile("child.js", """
            const events = require('internal/events');
            const fn = () => 1;
            events.on('local', v => require('probe').record('own listener got the same: ' + (v === fn)));
            require('probe').record('had listeners: ' + events.emit('local', fn));
            require('probe').record('nobody: ' + events.emit('nobody', fn));
            """);
        boot(SPAWN + """
            require('internal/events').on('other', () => {});
            run('/child.js');
            """);
        run(1);
        assertEquals(List.of("own listener got the same: true", "had listeners: true", "nobody: false", "exit 0"), rec.values);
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
    void messages_carry_native_handles() throws Exception {
        mount.addFile("child.js", "process.stdout.write('via message');");
        boot(SPAWN + """
            kernel.send(kernel.pid(), { out: require('test').sink(), zero: -0 });
            const { data } = kernel.tryReceive();
            probe.record('negative zero: ' + Object.is(data.zero, -0));
            try { kernel.send(kernel.pid(), { f() {} }); } catch (e) { probe.record(e.name); }
            run('/child.js', { stdout: data.out });
            """);
        run(1);
        assertEquals(List.of("negative zero: true", "DataCloneError", "exit 0"), rec.values);
        assertEquals(List.of("via message"), output);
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
    void the_watchdog_interrupts_a_runaway_lua_process() throws Exception {
        // Lua (Phase 20) runs on the same host: pcall cannot catch the interrupt.
        mount.addFile("child.lua", "require('probe').record('spinning') while true do pcall(function() while true do end end) end");
        boot(SPAWN + "run('/child.lua', { stderr: require('test').sink() });");
        until(() -> rec.values.contains("spinning"), "the child to spin");
        var watchdog = new Watchdog(kernel, TimeUnit.MILLISECONDS.toNanos(100), TimeUnit.SECONDS.toNanos(5));
        until(() -> {
            watchdog.check(System.nanoTime());
            return rec.values.contains("exit 1");
        }, "the watchdog to interrupt the child");
        assertTrue(String.join("", output).contains("Too long without yielding"), "stderr: " + output);
    }

    @Test
    void a_lua_process_is_killed_and_reports_its_code() throws Exception {
        mount.addFile("ok.lua", "require('probe').record('lua ' .. table.concat(arg, ' ')) process.exitCode = 3");
        mount.addFile("spin.lua", "require('probe').record('spinning') while true do end");
        boot(SPAWN + """
            const ok = kernel.spawn({ program: '/ok.lua', argv: ['bash', '/ok.lua', 'a', 'b'] });
            require('internal/kernel/promises').waitpid(ok).then(s => {
                probe.record('exit ' + s.code);
                // Only now: a spinning process holds the computer's permit.
                probe.record('spin ' + run('/spin.lua', { stderr: require('test').sink() }));
            });
            """);
        until(() -> rec.values.contains("spinning") && rec.values.contains("exit 3"), "the children to run");
        var spin = rec.values.stream().map(String::valueOf).filter(v -> v.startsWith("spin ")).findFirst().orElseThrow();
        kernel.kill(Integer.parseInt(spin.substring("spin ".length())), Signal.SIGKILL);
        until(() -> rec.values.contains("exit 137 SIGKILL"), "the kill; output " + output);
        assertTrue(rec.values.contains("lua a b"), "recorded " + rec.values);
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
    void exit_listeners_that_spin_after_the_first_step_meet_the_second() throws Exception {
        // The program spins in a module it imports (as under the ROM's launcher): its 'exit' listeners run in the
        // permit hold of the task the first step interrupted, so only the second step ends them. The conformance
        // case watchdog.hard runs the same through the real launcher.
        mount.addFile("spin.mjs", """
            require('probe').record('stubborn');
            for (;;) {}
            """);
        mount.addFile("stubborn.js", """
            process.on('exit', () => { for (;;) {} });
            (async () => { await import('/spin.mjs'); })();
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
    void exit_listeners_after_an_interrupted_timer_meet_the_second_step() throws Exception {
        // The interrupt of the timer must not land in the 'exit' listeners that run right after it.
        mount.addFile("stubborn.js", """
            process.on('exit', () => { for (;;) {} });
            setTimeout(() => { require('probe').record('stubborn'); for (;;) {} }, 50);
            """);
        boot(SPAWN + "run('/stubborn.js', { stderr: 'ignore' });");
        until(() -> {
            run(1);
            return rec.values.contains("stubborn");
        }, "the child to spin");
        var watchdog = new Watchdog(kernel, TimeUnit.MILLISECONDS.toNanos(100), TimeUnit.MILLISECONDS.toNanos(400));
        until(() -> {
            watchdog.check(System.nanoTime());
            return rec.values.stream().anyMatch(v -> String.valueOf(v).startsWith("exit "));
        }, "the watchdog to close the child");
        assertTrue(rec.values.contains("exit 137 SIGKILL"), "recorded " + rec.values);
    }

    @Test
    void the_watchdog_interrupts_catastrophic_regex_backtracking() throws Exception {
        // A back-reference forces TRegex's backtracking engine, which runs inside one builtin call: the interrupt must
        // reach it there as well.
        mount.addFile("regex.js", "require('probe').record('matching'); /^(a+)+\\1b$/.test('a'.repeat(64));");
        boot(SPAWN + "run('/regex.js', { stderr: require('test').sink() });");
        until(() -> rec.values.contains("matching"), "the child to match");
        var watchdog = new Watchdog(kernel, TimeUnit.MILLISECONDS.toNanos(100), TimeUnit.SECONDS.toNanos(5));
        until(() -> {
            watchdog.check(System.nanoTime());
            return rec.values.contains("exit 1");
        }, "the watchdog to interrupt the child");
        assertTrue(String.join("", output).contains("Too long without yielding"), "stderr: " + output);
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
            probe.record(Object.getPrototypeOf(test) === null);
            try { probe.record(String(test.echo.constructor('return this')() === globalThis)); } catch (e) { probe.record(e.name); }
            """);
        assertEquals(List.of("", "function", true, "true"), rec.values);
    }

    // ── Review fixes (18.2) ─────────────────────────────────────────────────────────

    /** A real API with a main-thread method (the generated method converts its arguments when the task runs). */
    public static final class MainThreadAPI implements IComputerAPI {
        @Override
        public String[] getNames() {
            return new String[]{ "main" };
        }

        @ScriptFunction(mainThread = true)
        public final String describe(Map<?, ?> table, ByteBuffer bytes, String text) {
            return table.get("a") + " " + bytes.remaining() + " " + text + " " + Thread.currentThread().getName();
        }
    }

    @Test
    void main_thread_methods_get_their_arguments_converted_before_the_task_leaves_the_process() throws Exception {
        var server = Executors.newSingleThreadExecutor(r -> new Thread(r, "server-thread"));
        var tasks = Collections.synchronizedList(new ArrayList<Future<Object[]>>());
        IContext context = new IContext() {
            private long nextId;

            @Override
            public synchronized long issueMainThreadTask(ScriptTask task) {
                var id = ++nextId;
                tasks.add(server.submit(() -> {
                    try {
                        task.execute();
                        return event("task_complete", id, true);
                    } catch (Exception e) {
                        return event("task_complete", id, false, "Java Exception Thrown: " + e);
                    }
                }));
                return id;
            }
        };
        try {
            boot(builder("""
                const probe = require('probe');
                try { probe.record(require('main').describe({ a: 1 }, new Uint8Array(3), 'hi')); } catch (e) { probe.record(e.message); }
                """).context(context).api(new MainThreadAPI()));
            until(() -> !tasks.isEmpty(), "the main-thread task");
            deliver(tasks.get(0).get(10, TimeUnit.SECONDS));
            assertEquals(List.of("1 3 hi server-thread"), rec.values);
        } finally {
            server.shutdownNow();
        }
    }

    @Test
    void sigkill_runs_no_exit_listener_catch_or_finally() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            process.on('exit', () => probe.record('listener'));
            try { require('t').wait(99); } catch (e) { probe.record('caught'); } finally { probe.record('finally'); }
            """);
        boot(SPAWN + "const pid = run('/child.js'); require('internal/events').on('go', () => kernel.kill(pid, 'SIGKILL'));");
        run(1);
        deliver(event("go"));
        until(() -> rec.values.contains("exit 137 SIGKILL"), "the child to end");
        assertEquals(List.of("exit 137 SIGKILL"), rec.values);
    }

    @Test
    void a_process_stuck_in_its_exit_listeners_can_be_killed() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            const t = require('t');
            process.on('exit', () => { probe.record('listener'); for (;;) t.wait(99); });
            """);
        mount.addFile("child2.js", """
            const probe = require('probe');
            process.on('exit', () => { probe.record('listener 2'); for (;;) {} });
            """);
        boot(SPAWN + """
            const a = run('/child.js');
            const events = require('internal/events');
            events.on('kill', () => kernel.kill(a, 'SIGKILL'));
            events.on('spawn', () => { const b = run('/child2.js'); events.on('term', () => kernel.kill(b, 'SIGTERM')); });
            """);
        until(() -> rec.values.contains("listener"), "the exit listener");
        deliver(event("kill"));
        until(() -> rec.values.contains("exit 137 SIGKILL"), "the child to be killed");

        deliver(event("spawn"));
        until(() -> rec.values.contains("listener 2"), "the second exit listener");
        // The spinning listener holds the permit: the signal comes from outside, as Ctrl+C would.
        kernel.kill(2, Signal.SIGTERM);
        until(() -> rec.values.contains("exit 143 SIGTERM"), "the second child to end");
        assertEquals(List.of("listener", "exit 137 SIGKILL", "listener 2", "exit 143 SIGTERM"), rec.values);
    }

    @Test
    void nested_functions_are_dropped_and_values_of_other_processes_never_cross() throws Exception {
        mount.addFile("child.js", """
            const probe = require('probe');
            const got = require('test').give();
            probe.record('child ' + typeof got[0] + ' ' + typeof got[1].f);
            """);
        boot(SPAWN + """
            const test = require('test');
            probe.record(JSON.stringify(Object.keys(test.echo({ f: () => 1, a: 1 }))));
            probe.record(typeof test.echo(() => 1));
            test.keep(() => 42);
            const own = test.give();
            probe.record('own ' + typeof own[0] + ' ' + typeof own[1].f);
            run('/child.js');
            """);
        run(1);
        assertEquals(List.of("[\"a\"]", "function", "own function function", "child undefined undefined", "exit 0"), rec.values);
    }

    @Test
    void objects_from_java_define_their_keys() throws Exception {
        boot("""
            const probe = require('probe');
            Object.defineProperty(Object.prototype, 'x', { set(v) { probe.record('setter ran'); }, configurable: true });
            const o = require('test').proto();
            delete Object.prototype.x;
            probe.record(Object.getPrototypeOf(o) === Object.prototype);
            probe.record(Object.prototype.hasOwnProperty.call(o, '__proto__') && o.polluted === undefined);
            probe.record(o.x);
            probe.record(({}).polluted === undefined);
            """);
        assertEquals(List.of(true, true, 1L, true), rec.values);
    }

    @Test
    void any_java_throwable_becomes_an_internal_error() throws Exception {
        boot("""
            const probe = require('probe');
            try { require('test').linkage(); } catch (e) { probe.record(e.message + ' ' + /secret|java|Linkage/.test(String(e.stack))); }
            """);
        assertEquals(List.of("Internal error in native method false"), rec.values);
    }

    @Test
    void callbacks_of_operations_run_on_the_process_s_thread() throws Exception {
        boot("""
            const probe = require('probe');
            const test = require('test');
            require('test/promises').where().then(name => probe.record('promise ' + name.startsWith('cc-graal-')));
            probe.record('blocking ' + test.where().startsWith('cc-graal-'));
            """);
        deliver(event("go"));
        // The blocking call returns first; the promise settles in a task after the main code.
        assertEquals(List.of("blocking true", "promise true"), rec.values);
    }

    @Test
    void spawn_is_limited() throws Exception {
        var old = CoreConfig.maxProcesses;
        CoreConfig.maxProcesses = 3;
        try {
            mount.addFile("child.js", "setInterval(() => {}, 1000);");
            boot("""
                const probe = require('probe');
                const kernel = require('internal/kernel');
                for (let i = 0; i < 3; i++) {
                    try { kernel.spawn({ program: '/child.js' }); probe.record('spawned'); } catch (e) { probe.record(e.code); }
                }
                """);
            assertEquals(List.of("spawned", "spawned", "EAGAIN"), rec.values);
        } finally {
            CoreConfig.maxProcesses = old;
        }
    }

    @Test
    void waitpid_is_for_the_parent_only() throws Exception {
        mount.addFile("sleeper.js", "setTimeout(() => {}, 1000);");
        mount.addFile("thief.js", """
            try { require('internal/kernel').waitpid(Number(process.argv[1])); } catch (e) { require('probe').record(e.code); }
            """);
        boot(SPAWN + "const a = run('/sleeper.js'); run('/thief.js', { argv: ['thief', String(a)] });");
        run(1);
        assertEquals(List.of("ECHILD", "exit 0"), rec.values);
    }

    @Test
    void the_event_of_a_call_is_not_lost_when_the_slice_ends_while_the_call_starts() throws Exception {
        // The computer's slice is always used up: the gate closes as soon as it opened.
        var paused = new TimeoutState() {
            {
                paused = true;
            }

            @Override
            public void refresh() {
            }
        };
        var issued = Collections.synchronizedList(new ArrayList<Long>());
        IContext context = task -> {
            task.execute();
            var id = 100L + issued.size();
            issued.add(id);
            return id;
        };
        boot(builder("""
            const probe = require('probe');
            probe.record(require('main').describe({ a: 1 }, new Uint8Array(0), 'x').split(' ')[0]);
            """).context(context).timeout(paused).api(new MainThreadAPI()));
        // Every slice asks for another tick here, so the ticks are delivered one by one.
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (issued.isEmpty()) {
            if (System.nanoTime() > deadline) throw new AssertionError("The task was never issued");
            deliver(event("cc:js-tick"));
        }
        deliver(event("task_complete", issued.get(0), true));
        while (!rec.values.contains("1")) {
            if (System.nanoTime() > deadline) throw new AssertionError("The call never woke; recorded " + rec.values);
            deliver(event("cc:js-tick"));
        }
        queue.clear();
    }
    @Test
    void a_child_ending_outside_the_slice_asks_for_a_tick_for_its_waiter() throws Exception {
        mount.addFile("child.js", "setInterval(() => {}, 1000);");
        boot(SPAWN + "run('/child.js');");
        run(1);
        queue.clear();
        // From outside handleEvent, as the watchdog or the heap guard would: the gate is closed.
        kernel.kill(1, Signal.SIGINT);
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (kernel.process(1) != null) {
            if (System.nanoTime() > deadline) throw new AssertionError("The child did not end");
            Thread.sleep(10);
        }
        assertTrue(queue.stream().anyMatch(e -> "cc:js-tick".equals(e[0])), "no tick was asked for");
        run(0);
        assertEquals(List.of("exit 130 SIGINT"), rec.values);
    }
}
