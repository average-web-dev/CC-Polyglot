// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.engine.MachineEnvironment;
import dev.averagewebdev.ccrhino.core.engine.MachineTimers;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Machine-level behaviour of the GraalJS host that the engine tests cannot see (wake-ups, failing between events). */
class GraalJSMachineTest {
    private final AtomicInteger ticks = new AtomicInteger();
    private final AtomicInteger timerIds = new AtomicInteger();
    private GraalJSMachine machine;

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

    private GraalJSMachine boot(String bios, String child) throws Exception {
        var mount = new MemoryMount();
        mount.addFile("child.js", child);
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(), ApiMethodSupplier.create(List.of()), "test", new FileSystem("hdd", mount), ticks::incrementAndGet,
            timers, kernel);
        machine = new GraalJSMachine(environment, new ByteArrayInputStream(bios.getBytes(StandardCharsets.UTF_8)));
        kernel.boot(machine);
        return machine;
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private static void until(BooleanSupplier condition, String what) throws InterruptedException {
        var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out waiting for " + what);
            Thread.sleep(10);
        }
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
}
