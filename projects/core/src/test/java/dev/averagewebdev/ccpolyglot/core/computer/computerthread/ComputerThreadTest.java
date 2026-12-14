// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer.computerthread;

import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.test.core.ConcurrentHelpers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.lessThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(value = 15)
@Execution(ExecutionMode.CONCURRENT)
public class ComputerThreadTest {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerThreadTest.class);
    private ComputerThreadRunner manager;

    @BeforeEach
    public void before() {
        manager = new ComputerThreadRunner();
    }

    @AfterEach
    public void after() {
        manager.close();
    }

    @Test
    public void testSoftAbort() throws Exception {
        var computer = manager.createWorker((executor, timeout) -> {
            executor.setRemainingTime(TimeoutState.TIMEOUT);
            assertFalse(timeout.isSoftAborted(), "Should not start soft-aborted");

            var delay = ConcurrentHelpers.waitUntil(timeout::isSoftAborted);
            assertThat("Should be soft aborted", delay * 1e-9, closeTo(7, 1.0));
            LOG.info("Slept for {}", delay);
        });

        manager.startAndWait(computer);
    }

    @Test
    public void testHardAbort() throws Exception {
        var computer = manager.createWorker((executor, timeout) -> {
            executor.setRemainingTime(TimeoutState.TIMEOUT);
            assertFalse(timeout.isHardAborted(), "Should not start soft-aborted");

            assertThrows(InterruptedException.class, () -> Thread.sleep(11_000), "Sleep should be hard aborted");
            assertTrue(timeout.isHardAborted(), "Thread should be hard aborted");
        });

        manager.startAndWait(computer);
    }

    @Test
    public void testNoPauseIfNoOtherMachines() throws Exception {
        var computer = manager.createWorker((executor, timeout) -> {
            var didPause = ConcurrentHelpers.waitUntil(timeout::isPaused, 5, TimeUnit.SECONDS);
            assertFalse(didPause, "Machine shouldn't have paused within 5s");
        });

        manager.startAndWait(computer);
    }

    @Test
    public void testPauseIfSomeOtherMachine() throws Exception {
        var computer = manager.createWorker((executor, timeout) -> {
            var budget = manager.thread().scaledPeriod();
            assertEquals(budget, TimeUnit.MILLISECONDS.toNanos(25), "Budget should be 25ms");

            var delay = ConcurrentHelpers.waitUntil(timeout::isPaused);
            // Linux appears to have much more accurate timing than Windows/OSX. Or at least on CI!
            var time = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux") ? 0.05 : 0.3;
            assertThat("Paused within a short time", delay * 1e-9, lessThanOrEqualTo(time));
        });

        manager.createLoopingComputer();

        manager.startAndWait(computer);
    }

    /** {@link ComputerThread#stop} returns once its workers ended, not at its timeout. */
    @Test
    public void testStopReturnsOnceWorkersEnded() throws Exception {
        manager.startAndWait(manager.createWorker((executor, timeout) -> {
        }));

        assertStopsQuickly(manager.thread());
    }

    /** A worker that died is replaced, and {@link ComputerThread#stop} still returns once the replacement ended. */
    @Test
    public void testStopAfterAWorkerDied() throws Exception {
        manager.createWorker((executor, timeout) -> {
            throw new WorkerDeath();
        }).executor().submit();

        var ran = new CountDownLatch(1);
        manager.createWorker((executor, timeout) -> ran.countDown()).executor().submit();
        assertTrue(ran.await(5, TimeUnit.SECONDS), "the replacement worker ran the next task");

        assertStopsQuickly(manager.thread());
    }

    private static void assertStopsQuickly(ComputerThread thread) throws InterruptedException {
        var start = System.nanoTime();
        assertTrue(thread.stop(5, TimeUnit.SECONDS), "the thread stopped");
        assertThat("stop() took (s)", (System.nanoTime() - start) * 1e-9, lessThan(1.0));
    }

    /** An error that ends the worker thread running it. */
    private static final class WorkerDeath extends Error {
        @java.io.Serial
        private static final long serialVersionUID = 1L;
    }
}
