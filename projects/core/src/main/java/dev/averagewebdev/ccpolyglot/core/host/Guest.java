// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * What the language-neutral process host ({@link HostProcess}: thread, loop, parking, permit, signals, timers) needs
 * from a language binding (the JS binding for JavaScript), made by the language's
 * {@link dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime#newGuest}. Nothing here names a language or a
 * polyglot type, so the host takes any language, on Truffle or not.
 * <p>
 * Every method but {@link #interrupt} and {@link #close} runs on the process's thread while it holds the permit.
 */
public interface Guest {
    /** How a call into the guest failed, as the host needs to know it. */
    enum FailureKind {
        /** The guest was cancelled: the process ended itself, or was killed. */
        CANCELLED,
        /** The guest was interrupted (a signal, the watchdog). */
        INTERRUPTED,
        /** The guest ran out of a resource (memory, stack). */
        EXHAUSTED,
        /** An uncaught guest error; the message describes it. */
        GUEST,
        /** Anything else (logged by the binding). */
        INTERNAL,
        /** An error the guest already got where it happened (thrown again by the engine later): nothing to do. */
        HANDLED,
    }

    record Failure(FailureKind kind, @Nullable String message) {
    }

    /** Create the guest's context and runtime. */
    void create();

    /** Run the program's main code. */
    void runMain(String program);

    /**
     * Call the listeners of an event. The arguments are shared by every process that listens (they are immutable), so
     * each guest makes its own values from them.
     */
    void dispatchEvent(String name, ListValue arguments);

    /**
     * What this guest's language counts indices and positions from (0 in JavaScript, 1 in Lua). A guest whose base is
     * not 0 shifts the {@code @Index} arguments of events itself ({@code IndexShape.ofEvent}) and passes the base to
     * its natives' arguments ({@code ValueArguments}).
     *
     * @return The base.
     */
    default int indexBase() {
        return 0;
    }

    void runTimer(int id);

    void runImmediate(int id);

    /** Call the listeners of a caught signal. */
    void signal(Signal signal);

    /** Settle the promise of a pending operation. */
    void settle(HostMachine.Operation operation);

    /** Run the exit listeners. @return The exit code they leave. */
    int runExitListeners(int code);

    /** Classify an exception a call into the guest threw. */
    Failure classify(RuntimeException e);

    /** Interrupt running guest code, from another thread; waits up to {@code wait} for it to stop. */
    void interrupt(Duration wait) throws TimeoutException;

    /** From inside a host call: no guest code of this process runs any more (it may return when a cancel is unwinding). */
    void cancelFromInside();

    /** Close the guest, from any thread; running code is cancelled. */
    void close();
}
