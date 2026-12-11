// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;

/** Makes the {@link HeapGuard} pick a process of the shared host, as if it had allocated far more than anyone else. */
public final class HeapGuardProbe {
    private static final long MIB = 1024 * 1024;

    private HeapGuardProbe() {
    }

    /**
     * Report a huge allocation of {@code pid} while it runs and let the guard check.
     *
     * @return Whether the guard killed it; {@code false} if it was not running on the host just then.
     */
    public static boolean pick(Kernel kernel, int pid) {
        if (!(kernel.machine() instanceof HostMachine machine)) return false;
        var process = machine.process(pid);
        if (process == null || kernel.permit().holder() != pid) return false;
        var guard = HeapGuard.instance();
        guard.sampled(process.thread().threadId(), 1024 * 1024 * MIB);
        return guard.checkNow() == process;
    }
}
