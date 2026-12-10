// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The CPU permit and the watchdog, with processes on virtual threads (as in Phase 18.2) and fake runtimes.
 */
class WatchdogTest {
    private static final long SOFT = 100;
    private static final long HARD = 200;

    private final List<String> calls = new ArrayList<>();
    private final Kernel kernel = new Kernel();
    private final Watchdog watchdog = new Watchdog(kernel, SOFT, HARD);

    private int run() {
        var pid = kernel.spawn(Kernel.ROOT, new Kernel.Spawn(List.of("loop"), "/", false, null, false, null, null));
        kernel.start(pid);
        kernel.attach(pid, new KernelTest.FakeRuntime(calls, pid));
        return pid;
    }

    @Test
    void permitHasOneHolder() throws InterruptedException {
        var permit = kernel.permit();
        assertEquals(CpuPermit.NONE, permit.holder());
        assertTrue(permit.tryAcquire(1));
        assertEquals(1, permit.holder());
        assertFalse(permit.tryAcquire(2));
        assertThrows(IllegalStateException.class, () -> permit.release(2));
        permit.release(1);
        assertEquals(CpuPermit.NONE, permit.holder());
        permit.acquire(2);
        assertEquals(2, permit.holder());
        permit.release(2);
    }

    @Test
    void blockedProcessesLetOthersRun() throws InterruptedException {
        var permit = kernel.permit();
        var order = new ArrayList<String>();
        var running = new AtomicInteger();
        var maxRunning = new AtomicInteger();
        var done = new CountDownLatch(4);
        for (var pid = 1; pid <= 4; pid++) {
            var self = pid;
            Thread.ofVirtual().start(() -> {
                try {
                    for (var step = 0; step < 3; step++) {
                        permit.acquire(self);
                        try {
                            maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
                            synchronized (order) {
                                order.add(self + ":" + step);
                            }
                            running.decrementAndGet();
                        } finally {
                            permit.release(self);
                        }
                        // A blocking call: the permit is free meanwhile.
                        Thread.sleep(1);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        assertTrue(done.await(10, TimeUnit.SECONDS));
        assertEquals(1, maxRunning.get(), "one process runs JS at a time");
        assertEquals(12, order.size());
    }

    @Test
    void softThenHard() {
        var pid = run();
        var permit = kernel.permit();
        assertTrue(permit.tryAcquire(pid));
        var since = permit.heldSince();

        assertEquals(Watchdog.Verdict.NONE, watchdog.check(since + SOFT - 1));
        assertEquals(Watchdog.Verdict.INTERRUPTED, watchdog.check(since + SOFT));
        assertEquals(Watchdog.Verdict.NONE, watchdog.check(since + SOFT + 1), "interrupted once per run");
        assertEquals(Watchdog.Verdict.KILLED, watchdog.check(since + HARD));
        assertEquals(List.of(pid + " interrupt", pid + " close"), calls);
        permit.release(pid);
        assertEquals(Watchdog.Verdict.NONE, watchdog.check(since + HARD * 10), "nobody holds the permit");
    }

    @Test
    void onlyTheRunawayProcess() {
        var quiet = run();
        var busy = run();
        var permit = kernel.permit();
        assertTrue(permit.tryAcquire(busy));
        watchdog.check(permit.heldSince() + HARD);
        permit.release(busy);
        assertEquals(List.of(busy + " close"), calls);
        assertNotNull(kernel.process(quiet));
    }

    @Test
    void theRootCannotBeEndedAlone() {
        var permit = kernel.permit();
        assertTrue(permit.tryAcquire(Kernel.ROOT));
        assertEquals(Watchdog.Verdict.NONE, watchdog.check(permit.heldSince() + SOFT));
        assertEquals(Watchdog.Verdict.ROOT, watchdog.check(permit.heldSince() + HARD));
        permit.release(Kernel.ROOT);
        assertEquals(List.of(), calls);
    }
}
