// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The best-effort heap guard (#19): who is picked, and that the pick is killed. */
class HeapGuardTest {
    private static final long MIB = 1024 * 1024;

    @Test
    void the_biggest_sampled_allocator_is_picked() {
        var victim = HeapGuard.chooseVictim(Map.of("a", 20 * MIB, "b", 40 * MIB, "c", 1 * MIB), 100 * MIB);
        assertEquals("b", victim);
    }

    @Test
    void small_allocators_are_not_picked_and_nobody_else_is() {
        assertNull(HeapGuard.chooseVictim(Map.of("a", 2 * MIB), 2 * MIB));
        assertNull(HeapGuard.chooseVictim(Map.<String, Long>of(), 0));
    }

    @Test
    void nobody_is_picked_when_the_allocation_is_not_graaljs() {
        // 40 MiB of 1 GiB sampled: the pressure comes from the rest of the server.
        assertNull(HeapGuard.chooseVictim(Map.of("a", 40 * MIB), 1024 * MIB));
    }

    @Test
    void only_the_window_counts() {
        var samples = new HeapGuard.Samples();
        var start = 1_000_000_000L;
        samples.add(start, 64 * MIB);
        samples.add(start + HeapGuard.WINDOW.toNanos() / 2, MIB);
        assertEquals(65 * MIB, samples.sum(start + HeapGuard.WINDOW.toNanos() / 2));
        assertEquals(MIB, samples.sum(start + HeapGuard.WINDOW.toNanos() + 1));
    }

    @Test
    void pressure_must_be_sustained_and_cools_down() {
        var pressure = new HeapGuard.Pressure();
        var second = TimeUnit.SECONDS.toNanos(1);
        var high = HeapGuard.PRESSURE_PERCENT;
        // A dip resets the count.
        assertFalse(pressure.update(high, 0));
        assertFalse(pressure.update(high, 2 * second));
        assertFalse(pressure.update(high - 10, 4 * second));
        assertFalse(pressure.update(high, 6 * second));
        assertFalse(pressure.update(high, 8 * second));
        assertTrue(pressure.update(high, 10 * second));
        // After a kill: nothing until the usage drops or the cooldown passed.
        for (var t = 12; t < 18; t += 2) assertFalse(pressure.update(99, t * second));
        assertFalse(pressure.update(HeapGuard.RELIEF_PERCENT - 1, 18 * second));
        assertFalse(pressure.update(high, 20 * second));
        assertFalse(pressure.update(high, 22 * second));
        assertTrue(pressure.update(high, 24 * second));
    }

    @Test
    void the_pick_is_killed_like_sigkill() throws Exception {
        var mount = new MemoryMount();
        mount.addFile("hog.js", "for (;;) new Array(1000);");
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(), ApiMethodSupplier.create(List.of()), "test", new FileSystem("hdd", mount), () -> {
            }, MachineTimers.NONE, kernel);
        var bios = "require('internal/kernel').spawn({ program: '/hog.js' });";
        var machine = new GraalJSMachine(environment, new ByteArrayInputStream(bios.getBytes(StandardCharsets.UTF_8)));
        kernel.boot(machine);
        try {
            Thread.ofVirtual().start(() -> machine.handleEvent(null, null));
            var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            GraalProcess hog = null;
            while (hog == null || kernel.permit().holder() != hog.pid) {
                if (System.nanoTime() > deadline) throw new AssertionError("The hog never ran");
                hog = machine.process(1);
                Thread.sleep(10);
            }
            // Far more than the rest of the JVM (other tests) allocated in the window, so the hog's share is enough.
            HeapGuard.instance().sampled(hog.thread().threadId(), 1024 * 1024 * MIB);
            assertSame(hog, HeapGuard.instance().checkNow());
            while (kernel.process(1) != null) {
                if (System.nanoTime() > deadline) throw new AssertionError("The hog was not killed");
                Thread.sleep(10);
            }
            assertNotNull(hog);
        } finally {
            machine.close();
        }
    }
}
