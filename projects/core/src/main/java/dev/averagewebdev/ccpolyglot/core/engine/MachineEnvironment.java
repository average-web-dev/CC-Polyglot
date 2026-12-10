// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.core.computer.GlobalEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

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
 * @param events       The events the computer has queued behind the one being handled. A machine whose processes run
 *                     on threads of their own (GraalJS) takes them all at once: each of its slices may produce several
 *                     events, so handling one per slice would overflow the computer's bounded queue and lose events.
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
    Kernel kernel,
    PendingEvents events
) {
    /** An environment without a queue of its own (tests that drive a machine by hand). */
    public MachineEnvironment(
        IContext context, MetricsObserver metrics, TimeoutState timeout, Iterable<IComputerAPI> apis,
        MethodSupplier<ApiMethod> apiMethods, String hostString, @Nullable FileSystem fileSystem, Runnable scheduleTick,
        MachineTimers timers, Kernel kernel
    ) {
        this(context, metrics, timeout, apis, apiMethods, hostString, fileSystem, scheduleTick, timers, kernel, PendingEvents.NONE);
    }

    /** The computer's queued events. */
    public interface PendingEvents {
        PendingEvents NONE = new PendingEvents() {
            @Override
            public boolean next(Predicate<PendingEvent> wanted) {
                return false;
            }

            @Override
            public @Nullable PendingEvent poll(Predicate<PendingEvent> wanted) {
                return null;
            }
        };

        /** Whether the next waiting event is {@code wanted}. */
        boolean next(Predicate<PendingEvent> wanted);

        /** Take the next waiting event if it is {@code wanted}, else {@code null} (the queue keeps its order). */
        @Nullable PendingEvent poll(Predicate<PendingEvent> wanted);
    }

    /** A queued event: its name and arguments. */
    @SuppressWarnings("ArrayRecordComponent")
    public record PendingEvent(String name, @Nullable Object @Nullable [] args) {
    }
}
