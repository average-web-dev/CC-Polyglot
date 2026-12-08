// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.core.apis.SystemAPI;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.test.core.apis.BasicApiEnvironment;
import dev.averagewebdev.ccrhino.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The kernel on Rhino (Phase 18.1): {@code internal/kernel} ({@link JSKernelModule}) and {@link RhinoProcess}, with
 * processes as thread trees of one context. Like {@link JSTimersTest}, the test plays the computer.
 */
class JSKernelModuleTest {
    private static final String PRELUDE = """
        var kernel = require('internal/kernel');
        var loop = require('internal/loop');
        var system = require('internal/system');
        var events = require('internal/events');
        var parallel = require('internal/parallel');
        var probe = require('probe');
        var clock = require('clock');
        function at(label) { probe.record(label + '@' + clock.now()); }
        function process(argv, options) {
            var o = options || {};
            o.argv = argv; o.cwd = '/';
            var pid = kernel.spawn(o).pid;
            kernel.start(pid);
            return pid;
        }
        // Run `body` as the process `pid` (the ROM's job body), reporting how it ended.
        function run(pid, body) {
            parallel.spawn(function () {
                try {
                    parallel.waitForAll(function () { kernel.attach(pid); body(); });
                    at(pid + ' returned');
                } catch (e) {
                    at(pid + ' ended ' + e.message + ' ' + kernel.signalOf(e));
                }
            });
        }
        """;

    private final JSMachineBuilder.Recorder rec = new JSMachineBuilder.Recorder();
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();
    private final Map<Integer, Long> timers = new HashMap<>();
    private final Kernel kernel = new Kernel(() -> 5);
    private int nextTimer = 0;
    private long now = 0;
    private @Nullable JSMachine machine;

    private final MachineTimers clock = new MachineTimers() {
        @Override
        public Started start(long ticks) {
            var id = nextTimer++;
            timers.put(id, now + ticks);
            return new Started(id, now + ticks);
        }

        @Override
        public void cancel(int id) {
            timers.remove(id);
        }
    };

    private final SystemAPI system = new SystemAPI(new BasicApiEnvironment(new BasicEnvironment()) {
        @Override
        public int startTimer(long ticks) {
            return clock.start(ticks).id();
        }

        @Override
        public void cancelTimer(int id) {
            clock.cancel(id);
        }

        @Override
        public void queueEvent(String event, @Nullable Object... args) {
            var queued = new Object[1 + (args == null ? 0 : args.length)];
            queued[0] = event;
            if (args != null) System.arraycopy(args, 0, queued, 1, args.length);
            queue.add(queued);
        }
    });

    private void boot(String bios) throws Exception {
        machine = new JSMachineBuilder()
            .api(system)
            .api(rec, rec.methods())
            .api("clock", Map.<String, ApiMethod>of("now", (target, context, args) -> MethodResult.of(now)))
            .timers(clock)
            .kernel(kernel)
            .scheduleTick(() -> queue.add(new Object[]{ "cc:js-tick" }))
            .bios(PRELUDE + bios)
            .build();
        kernel.boot(machine);
        deliver(null);
        drain();
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private void deliver(@Nullable String name, Object... args) {
        var result = kernel.handleEvent(name, args);
        assertFalse(result.isError(), () -> name + " failed: " + result.getMessage());
    }

    private void drain() {
        for (var i = 0; !queue.isEmpty(); i++) {
            if (i > 100_000) fail("the event loop never goes idle");
            var event = queue.poll();
            deliver((String) event[0], Arrays.copyOfRange(event, 1, event.length));
        }
    }

    private void gameTicks(int count) {
        for (var i = 0; i < count; i++) {
            now++;
            var expired = new ArrayList<Integer>();
            timers.forEach((id, due) -> {
                if (due <= now) expired.add(id);
            });
            expired.sort(Comparator.reverseOrder());
            for (var id : expired) {
                timers.remove(id);
                queue.add(new Object[]{ "timer", (double) id });
            }
            drain();
        }
    }

    @Test
    void default_action_ends_the_process_wherever_it_blocks() throws Exception {
        boot("""
            var pid = process(['sleeper']);
            run(pid, function () { system.sleep(1000); });
            loop.schedule(function () { at('kill ' + kernel.kill(pid, 'SIGTERM')); }, 2, false, true);
            """);
        gameTicks(3);
        assertEquals(List.of("kill true@2", "1 ended Terminated SIGTERM@2"), rec.values);
    }

    @Test
    void a_process_killing_itself_is_unwound() throws Exception {
        boot("""
            var pid = process(['self']);
            run(pid, function () {
                try {
                    kernel.kill(kernel.self(), 15);
                    at('not unwound');
                } catch (e) {
                    at('caught ' + kernel.signalOf(e));
                }
                system.sleep(1);
                at('still running');
            });
            """);
        gameTicks(2);
        assertEquals(List.of("caught SIGTERM@0", "1 ended Terminated SIGTERM@0"), rec.values,
            "the error unwinds the caller, and the process has ended anyway");
    }

    @Test
    void a_signal_before_the_process_runs_is_thrown_by_attach() throws Exception {
        boot("""
            var pid = process(['late']);
            at('kill ' + kernel.kill(pid, 'SIGKILL'));
            run(pid, function () { at('must not run'); });
            """);
        assertEquals(List.of("kill true@0", "1 ended Killed SIGKILL@0"), rec.values);
    }

    @Test
    void caught_signals_run_in_the_process() throws Exception {
        boot("""
            kernel.onSignal(function (pid, name, number) {
                at('handler ' + pid + ' ' + name + ' ' + number + ' in ' + kernel.self());
                system.sleep(1);
                at('handler blocked and woke');
            });
            var pid = process(['catcher']);
            run(pid, function () {
                kernel.catchSignal(kernel.self(), 'SIGUSR1', true);
                system.sleep(5);
            });
            loop.schedule(function () { at('kill ' + kernel.kill(pid, 'SIGUSR1')); }, 1, false, true);
            """);
        gameTicks(6);
        assertEquals(List.of("kill true@1", "handler 1 SIGUSR1 10 in 1@1", "handler blocked and woke@2",
            "1 returned@5"), rec.values);
    }

    @Test
    void stop_and_continue_hold_the_process() throws Exception {
        boot("""
            kernel.onStateChange(function (pid) { at('state ' + pid + ' ' + kernel.isStopped(pid)); });
            var pid = process(['ticker']);
            run(pid, function () { for (var i = 0; i < 3; i++) { system.sleep(1); at('tick'); } });
            loop.schedule(function () { kernel.kill(pid, 'SIGTSTP'); }, 1, false, true);
            loop.schedule(function () { kernel.kill(pid, 'SIGCONT'); }, 5, false, true);
            """);
        gameTicks(8);
        assertEquals(List.of("tick@1", "state 1 true@1", "state 1 false@5", "tick@5", "tick@6", "1 returned@6"),
            rec.values);
    }

    @Test
    void ctrl_c_and_ctrl_z_reach_the_foreground_group() throws Exception {
        boot("""
            kernel.handleSignals();
            var shell = process(['bash'], { session: { tty: 5 } });
            var job = process(['vi'], { group: true });
            run(shell, function () { system.sleep(100); });
            run(job, function () { system.sleep(100); });
            kernel.setForeground(5, kernel.info(job).pgid);
            at('fg ' + kernel.foreground(5));
            """);
        deliver("tty_suspend", 5.0);
        assertTrue(kernel.process(2).stopped());
        deliver("terminate", 0.0);
        drain();
        assertEquals(List.of("fg 2@0", "2 ended Interrupted SIGINT@0"), rec.values,
            "TTY 0 is the visible console, the shell's group is left alone");
        assertNotNull(kernel.process(1));
    }

    @Test
    void events_reach_other_processes_as_copies() throws Exception {
        boot("""
            kernel.setCloner(function (args) { return JSON.parse(JSON.stringify(args)); });
            var sent = { n: 1 };
            var seen = {};
            events.on('k', function (o) { seen.root = o; });
            events.on('native', function (o) { seen.nativeRoot = o; });
            var pid = process(['listener']);
            run(pid, function () {
                events.on('k', function (o) { seen.process = o; });
                events.on('native', function (o) { seen.nativeProcess = o; });
                system.sleep(3);
            });
            loop.schedule(function () {
                events.emit('k', sent);
                at('root ' + (seen.root === sent) + ' process ' + (seen.process !== sent && seen.process.n === 1));
            }, 1, false, true);
            loop.schedule(function () {
                at('native ' + (seen.nativeRoot !== seen.nativeProcess) + ' ' + seen.nativeProcess.a);
            }, 2, false, true);
            """);
        gameTicks(1);
        queue.add(new Object[]{ "native", Map.of("a", 1.0) });
        gameTicks(3);
        assertEquals(List.of("root true process true@1", "native true 1@2", "1 returned@3"), rec.values);
    }

    @Test
    void a_program_changes_only_its_own_processes() throws Exception {
        boot("""
            function attempt(label, fn) {
                try { fn(); at(label + ' ok'); } catch (e) { at(label + ' ' + e.code); }
            }
            var victim = process(['victim'], { session: { tty: 3 } });
            run(victim, function () { system.sleep(1000); });
            var intruder = process(['intruder'], { session: { tty: 4 } });
            run(intruder, function () {
                var child = process(['child'], { group: true });
                attempt('own child', function () { kernel.setCwd(child, '/tmp'); kernel.exit(child); });
                attempt('setCwd', function () { kernel.setCwd(victim, '/tmp'); });
                attempt('setArgv', function () { kernel.setArgv(victim, ['spoofed']); });
                attempt('setService', function () { kernel.setService(victim, 'fake'); });
                attempt('catchSignal', function () { kernel.catchSignal(victim, 'SIGTERM', true); });
                attempt('exiting', function () { kernel.exiting(victim); });
                attempt('exit', function () { kernel.exit(victim); });
                attempt('setForeground', function () { kernel.setForeground(3, kernel.pgid(kernel.self())); });
                attempt('handleSignals', function () { kernel.handleSignals(); });
                attempt('onSignal', function () { kernel.onSignal(function () {}); });
                attempt('setCloner', function () { kernel.setCloner(function (v) { return v; }); });
                attempt('postRoot', function () { loop.postRoot(function () {}); });
                at('victim ' + kernel.info(victim).argv.join(' ') + ' ' + kernel.info(victim).cwd + ' fg ' + kernel.foreground(3));
            });
            """);
        assertEquals(List.of(
            "own child ok@0", "setCwd EPERM@0", "setArgv EPERM@0", "setService EPERM@0", "catchSignal EPERM@0",
            "exiting EPERM@0", "exit EPERM@0", "setForeground EPERM@0", "handleSignals EPERM@0", "onSignal EPERM@0",
            "setCloner EPERM@0", "postRoot EPERM@0", "victim victim / fg 1@0", "2 returned@0"
        ), rec.values);
    }
}
