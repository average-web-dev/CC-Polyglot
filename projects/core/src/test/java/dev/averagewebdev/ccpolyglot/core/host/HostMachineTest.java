// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.lang.js.JsContexts;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Machine-level behaviour of the GraalJS host that the engine tests cannot see (wake-ups, failing between events). */
class HostMachineTest {
    private final AtomicInteger ticks = new AtomicInteger();
    private final AtomicInteger timerIds = new AtomicInteger();
    private HostMachine machine;

    private final MachineTimers timers = new MachineTimers() {
        @Override
        public Started start(long ticks) {
            // Never fires: the processes stay idle.
            return new Started(timerIds.incrementAndGet(), Long.MAX_VALUE);
        }

        @Override
        public void cancel(int id) {
        }
    };

    private HostMachine boot(String init, String child) throws Exception {
        return boot(init, child, null);
    }

    /** Boot {@code init}, with {@code slow} (if given) mounted at {@code /slow}. */
    private HostMachine boot(String init, String child, @Nullable Mount slow) throws Exception {
        var mount = new MemoryMount();
        mount.addFile("child.js", child);
        var fileSystem = new FileSystem("hdd", mount);
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(), ApiMethodSupplier.create(List.of()), "test", fileSystem, ticks::incrementAndGet, timers, kernel);
        if (slow != null) fileSystem.mount("slow", "slow", slow);
        machine = new HostMachine(environment, ComputerBootstrap.mountInit(fileSystem, init));
        kernel.boot(machine);
        return machine;
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private static final long MILLIS_100 = TimeUnit.MILLISECONDS.toNanos(100);
    /** The OS is up: work after this slice has the normal budget. */
    private static final String BOOTED = "require('internal/kernel').endBoot();\n";

    /** A drive whose {@code index.js} takes {@code millis} to open: a ROM module loading on a cold, busy server. */
    private static Mount slowDrive(long millis) {
        var files = new MemoryMount().addFile("index.js", "exports.loaded = true;");
        return new Mount() {
            @Override
            public boolean exists(String path) throws IOException {
                return files.exists(path);
            }

            @Override
            public boolean isDirectory(String path) throws IOException {
                return files.isDirectory(path);
            }

            @Override
            public void list(String path, List<String> contents) throws IOException {
                files.list(path, contents);
            }

            @Override
            public long getSize(String path) throws IOException {
                return files.getSize(path);
            }

            @Override
            public SeekableByteChannel openForRead(String path) throws IOException {
                try {
                    Thread.sleep(millis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return files.openForRead(path);
            }
        };
    }

    /** Whether the computer still runs 1.5 s after its start, watched with a soft limit of 100 ms (boot: {@code bootNanos}). */
    private static boolean firstEventSurvives(HostMachine machine, long bootNanos) throws Exception {
        var done = new java.util.concurrent.atomic.AtomicBoolean();
        var watchdog = Thread.ofPlatform().daemon().start(() -> {
            while (!done.get()) {
                HostWatchdog.check(machine, System.nanoTime(), MILLIS_100, TimeUnit.SECONDS.toNanos(30), bootNanos);
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
        try {
            if (machine.handleEvent(null, null).isError()) return false;
            // The load takes 600 ms, possibly after the first event; the watchdog checks meanwhile.
            Thread.sleep(1500);
            return !machine.handleEvent("timer", new Object[]{ 1 }).isError();
        } finally {
            done.set(true);
            watchdog.join();
        }
    }

    private static void until(BooleanSupplier condition, String what) throws InterruptedException {
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out waiting for " + what);
            Thread.sleep(10);
        }
    }

    @Test
    void the_engine_warms_up_with_the_sandboxs_options() {
        // Runs the warm-up script in a context built like a process's; a sandbox option it trips over would throw.
        JsContexts.warmUp();
    }

    @Test
    void listening_to_all_events_leaves_out_the_internal_ones() throws Exception {
        var machine = boot("setTimeout(() => {}, 1e9);", "");
        assertFalse(machine.handleEvent(null, null).isError());
        var root = java.util.Objects.requireNonNull(machine.process(0));
        machine.locked(() -> assertFalse(root.listensTo("alarm")));
        root.listenAll(true);
        machine.locked(() -> {
            assertTrue(root.listensTo("alarm"));
            assertTrue(root.listensTo("key"));
            assertFalse(root.listensTo(HostMachine.MESSAGE_EVENT));
            assertFalse(root.listensTo(HostMachine.CHILD_EVENT));
        });
        root.listenAll(false);
        machine.locked(() -> assertFalse(root.listensTo("alarm")));
    }

    @Test
    void idle_processes_do_not_wake_each_other() throws Exception {
        var machine = boot("""
            const kernel = require('internal/kernel');
            kernel.spawn({ program: '/child.js' });
            setTimeout(() => {}, 1e9);
            """, "setTimeout(() => {}, 1e9);");
        assertFalse(machine.handleEvent(null, null).isError());
        until(() -> machine.process(1) != null && timerIds.get() >= 2, "both timers");
        Thread.sleep(200);
        var before = machine.wakeups();
        Thread.sleep(500);
        // A busy hand-over between the computer thread and idle processes woke thousands of times here.
        var woken = machine.wakeups() - before;
        assertTrue(woken < 10, "woken " + woken + " times while idle");
    }

    @Test
    void a_caught_signal_from_outside_a_slice_asks_for_a_tick() throws Exception {
        // The child only waits (a handle, no timer): nothing else would ask for the tick its signal listener runs in.
        var machine = boot("""
            require('internal/kernel').spawn({ program: '/child.js' });
            require('internal/loop').handle();
            """, """
            process.on('SIGTERM', () => process.exit(5));
            require('internal/loop').handle();
            """);
        assertFalse(machine.handleEvent(null, null).isError());
        var kernel = machine.kernel();
        until(() -> {
            var child = kernel.lookup(1);
            return child != null && child.catches(Signal.SIGTERM);
        }, "the child to catch SIGTERM");
        Thread.sleep(200);
        var before = ticks.get();
        assertTrue(kernel.kill(1, Signal.SIGTERM));
        assertEquals(before + 1, ticks.get(), "the signal asked for a tick");
        assertFalse(machine.handleEvent(null, null).isError());
        until(() -> {
            var child = kernel.lookup(1);
            return child == null || child.exiting();
        }, "the child to end");
    }

    @Test
    void the_roots_start_asks_for_no_tick_but_a_process_started_outside_a_slice_does() throws Exception {
        var machine = boot("setTimeout(() => {}, 1e9);", "setTimeout(() => {}, 1e9);");
        assertFalse(machine.handleEvent(null, null).isError());
        // The root's slice follows its start at once. A tick asked for before the computer runs may be dropped, and
        // the machine then believed one queued and asked for none again: a process started from outside never ran.
        assertEquals(0, ticks.get(), "no tick for the root, which went idle in its slice");

        var kernel = machine.kernel();
        var pid = kernel.spawn(Kernel.ROOT, new Kernel.Spawn(List.of("child"), "/", false, null, false, null, null));
        kernel.start(pid, Kernel.Exec.of("/child.js"));
        assertEquals(1, ticks.get(), "a tick for the process started outside a slice");
        assertFalse(machine.handleEvent(HostMachine.TICK_EVENT, null).isError());
        until(() -> timerIds.get() >= 2, "the child to run");
    }

    @Test
    void a_failure_between_events_asks_for_a_tick_and_is_reported_after_close() throws Exception {
        var machine = boot("setTimeout(() => {}, 1e9);", "");
        assertFalse(machine.handleEvent(null, null).isError());
        var before = ticks.get();
        machine.fail("Out of memory");
        machine.fail("Again");
        assertEquals(before + 1, ticks.get(), "one tick for the first failure");
        machine.close();
        var result = machine.handleEvent("timer", new Object[]{ 1 });
        assertTrue(result.isError(), "a closed machine reports its failure");
        assertEquals("Out of memory", result.getMessage());
    }

    @Test
    void the_watchdog_interrupts_a_runaway_bios_and_stops_the_computer() throws Exception {
        var machine = boot(BOOTED + "setImmediate(() => { for (;;) {} });", "");
        // The init goes on outside the computer's slot after the gate closed; the watchdog thread ends it.
        machine.handleEvent(null, null);
        until(() -> {
            HostWatchdog.check(machine, System.nanoTime(), MILLIS_100, TimeUnit.SECONDS.toNanos(30), TimeUnit.SECONDS.toNanos(30));
            return machine.process(Kernel.ROOT) == null || machine.kernel().permit().holder() != Kernel.ROOT;
        }, "the watchdog to interrupt the init");
        var result = machine.handleEvent("timer", new Object[]{ 1 });
        assertTrue(result.isError(), "the computer stops");
        assertEquals(TimeoutState.ABORT_MESSAGE, result.getMessage());
    }

    @Test
    void the_watchdog_closes_a_bios_past_the_hard_limit() throws Exception {
        var machine = boot(BOOTED + "setImmediate(() => { for (;;) {} });", "");
        machine.handleEvent(null, null);
        until(() -> {
            HostWatchdog.check(machine, System.nanoTime(), MILLIS_100, 0, TimeUnit.SECONDS.toNanos(30));
            return machine.handleEvent("timer", new Object[]{ 1 }).isError();
        }, "the watchdog to close the machine");
        assertEquals(TimeoutState.ABORT_MESSAGE, machine.handleEvent("timer", new Object[]{ 1 }).getMessage());
    }

    @Test
    void a_slow_module_load_during_the_boot_is_not_cut_short() throws Exception {
        // Loading takes 600 ms, six times the soft limit: only the boot's budget lets it finish.
        var machine = boot("require('/slow/index.js'); setTimeout(() => {}, 1e9);", "", slowDrive(600));
        assertTrue(firstEventSurvives(machine, TimeUnit.SECONDS.toNanos(30)), "the root loads the module");
    }

    @Test
    void a_slow_module_load_after_the_boot_is_too_long_without_yielding() throws Exception {
        var machine = boot(BOOTED + "setImmediate(() => require('/slow/index.js')); setTimeout(() => {}, 1e9);", "", slowDrive(600));
        assertFalse(firstEventSurvives(machine, TimeUnit.SECONDS.toNanos(30)), "the normal limit applies");
    }

    @Test
    void the_boot_has_a_limit_too() throws Exception {
        var machine = boot("require('/slow/index.js'); setTimeout(() => {}, 1e9);", "", slowDrive(600));
        assertFalse(firstEventSurvives(machine, MILLIS_100), "the boot's own limit applies");
    }
}
