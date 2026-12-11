// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import java.util.concurrent.Semaphore;

/**
 * The right to run code on a computer: its slot of the {@code ComputerThread} budget. One process holds it at a time; a
 * process takes it before it runs its code and gives it up while it is blocked (a sleep, a peripheral call, waiting for
 * input), so another process of the computer can run meanwhile. Waiters get it in order (fair).
 * <p>
 * The {@link Watchdog} reads who holds it since when. With a thread per process ({@link dev.averagewebdev.ccpolyglot.core.machine.IMachine#ownsThreads()}) each process
 * takes it itself; a machine that runs the whole computer on one thread per event (the test machines) has the
 * {@link Kernel} hold it as the root process around each event.
 */
public final class CpuPermit {
    /** {@link #holder()} when nobody holds the permit. */
    public static final int NONE = -1;

    private final Semaphore semaphore = new Semaphore(1, true);
    /** Who holds the permit since when, published together (the watchdog reads it from another thread). */
    private volatile Hold hold = new Hold(NONE, 0);

    /** Who holds the permit ({@link #NONE}: nobody) since when ({@link System#nanoTime()}). */
    public record Hold(int pid, long since) {
    }

    /** Wait for the permit, then hold it for {@code pid}. */
    public void acquire(int pid) throws InterruptedException {
        semaphore.acquire();
        taken(pid);
    }

    /** Take the permit for {@code pid} if it is free. */
    public boolean tryAcquire(int pid) {
        if (!semaphore.tryAcquire()) return false;
        taken(pid);
        return true;
    }

    private void taken(int pid) {
        hold = new Hold(pid, System.nanoTime());
    }

    /** Give the permit up; {@code pid} must hold it. */
    public void release(int pid) {
        var holder = hold.pid();
        if (holder != pid) throw new IllegalStateException("Process " + pid + " does not hold the CPU permit (" + holder + " does)");
        hold = new Hold(NONE, 0);
        semaphore.release();
    }

    /** The process holding the permit, or {@link #NONE}. */
    public int holder() {
        return hold.pid();
    }

    /** When the current holder took the permit ({@link System#nanoTime()}). */
    public long heldSince() {
        return hold.since();
    }

    /** The holder and since when, read at once (a watchdog on another thread never pairs one with the other's time). */
    public Hold hold() {
        return hold;
    }
}
