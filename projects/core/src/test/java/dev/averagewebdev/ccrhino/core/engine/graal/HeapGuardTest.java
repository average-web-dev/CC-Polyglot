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
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The best-effort heap guard (#19): who is picked, and that the pick is killed. */
class HeapGuardTest {
    private static final long MIB = 1024 * 1024;

    @Test
    void the_biggest_sampled_allocator_is_picked() {
        var victim = HeapGuard.chooseVictim(Map.of("a", 20 * MIB, "b", 40 * MIB, "c", 1 * MIB),
            List.of(new HeapGuard.Holder<>("c", 1)));
        assertEquals("b", victim);
    }

    @Test
    void small_allocators_are_not_picked_the_longest_permit_holder_is() {
        var victim = HeapGuard.chooseVictim(Map.of("a", 2 * MIB),
            List.of(new HeapGuard.Holder<>("late", 200), new HeapGuard.Holder<>("early", 100)));
        assertEquals("early", victim);
    }

    @Test
    void nobody_is_picked_without_candidates() {
        assertNull(HeapGuard.chooseVictim(Map.<String, Long>of(), List.of()));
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
            HeapGuard.instance().sampled(hog.thread().threadId(), 64 * MIB);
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
