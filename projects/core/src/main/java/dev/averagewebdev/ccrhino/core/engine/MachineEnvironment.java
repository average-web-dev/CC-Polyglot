// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.core.methods.MethodSupplier;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;

/**
 * Arguments used to construct an {@link IMachine}.
 *
 * @param context      The context to execute main-thread tasks with.
 * @param metrics      A sink to submit metrics to.
 * @param timeout      The current timeout state. This should be used by the machine to interrupt its execution.
 * @param apis         APIs to expose to scripts. Each API is registered under all names in {@link IComputerAPI#getNames()}.
 * @param apiMethods   A {@link MethodSupplier} to find methods on returned values.
 * @param hostString   A {@linkplain GlobalEnvironment#getHostString() host string} to identify the current environment.
 * @param fileSystem   The computer's filesystem, used by {@code require()} to load modules. May be null in tests.
 * @param scheduleTick Called by the machine when it has internal pending work (microtasks, setImmediate) that must
 *                     run even if no CC event arrives. The implementation should enqueue a synthetic tick event so
 *                     the machine's {@code handleEvent} is called again soon. No-op for non-JS runtimes.
 * @param timers       The computer's game-tick timers, used by the JS timers ({@code setTimeout} &amp; co.).
 * @param kernel       The computer's kernel, which owns the process model (Phase 18.1): the machine hosts its processes
 *                     and routes input through it.
 * @see IMachine.Factory
 */
public record MachineEnvironment(
    IContext context,
    MetricsObserver metrics,
    TimeoutState timeout,
    Iterable<IComputerAPI> apis,
    MethodSupplier<ApiMethod> apiMethods,
    String hostString,
    @Nullable FileSystem fileSystem,
    Runnable scheduleTick,
    MachineTimers timers,
    Kernel kernel
) {
}
