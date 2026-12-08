// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.kernel.CpuPermit;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * The watchdog of every GraalJS computer: one daemon thread that checks each machine's {@link CpuPermit} every
 * {@value #PERIOD_MS} ms ({@link dev.averagewebdev.ccrhino.core.kernel.Watchdog}). A process holding it for
 * {@link TimeoutState#TIMEOUT} is interrupted and ends with "Too long without yielding"; one still holding it after
 * {@link TimeoutState#ABORT_TIMEOUT} more is closed. The root process (the bios) running away stops the computer.
 */
final class GraalWatchdog {
    private static final Logger LOG = LoggerFactory.getLogger(GraalWatchdog.class);
    static final long PERIOD_MS = 50;

    private static final Set<GraalJSMachine> MACHINES = ConcurrentHashMap.newKeySet();
    private static volatile boolean started;

    private GraalWatchdog() {
    }

    static void register(GraalJSMachine machine) {
        MACHINES.add(machine);
        if (started) return;
        synchronized (GraalWatchdog.class) {
            if (started) return;
            started = true;
            var thread = new Thread(GraalWatchdog::run, "CC: Rhino GraalJS watchdog");
            thread.setDaemon(true);
            thread.start();
        }
    }

    static void unregister(GraalJSMachine machine) {
        MACHINES.remove(machine);
    }

    private static void run() {
        while (true) {
            try {
                TimeUnit.MILLISECONDS.sleep(PERIOD_MS);
            } catch (InterruptedException e) {
                return;
            }
            var now = System.nanoTime();
            for (var machine : MACHINES) {
                try {
                    check(machine, now, TimeoutState.TIMEOUT, TimeoutState.TIMEOUT + TimeoutState.ABORT_TIMEOUT);
                } catch (RuntimeException e) {
                    LOG.error("GraalJS watchdog failed for computer {}", machine.name(), e);
                }
            }
        }
    }

    /** Check one machine at {@code now}: the kernel's watchdog for processes, the root here. */
    static void check(GraalJSMachine machine, long now, long softNanos, long hardNanos) {
        var hold = machine.kernel().permit().hold();
        if (hold.pid() == Kernel.ROOT) {
            var held = now - hold.since();
            if (held >= hardNanos) {
                machine.fail(TimeoutState.ABORT_MESSAGE);
                machine.close();
            } else if (held >= softNanos) {
                var root = machine.process(Kernel.ROOT);
                machine.fail(TimeoutState.ABORT_MESSAGE);
                if (root != null) root.interrupt();
            }
            return;
        }
        machine.watchdog().check(now);
    }
}
