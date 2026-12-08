// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import org.jspecify.annotations.Nullable;
import org.mozilla.javascript.Callable;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;

/**
 * A process on Rhino (Phase 18.1): a job's thread tree in the computer's single context — the outermost running
 * thread that carries the pid ({@link EventLoop#threadOfPid}), and its descendants. Every method runs while the
 * context is entered (the kernel is only called from inside the machine).
 */
final class RhinoProcess implements ProcessRuntime {
    /** The property of the error a signal ends a process with: the signal's name (the ROM's {@code signalOf}). */
    static final String SIGNAL_PROPERTY = "__ccSignal";

    private final EventLoop loop;
    private final Scriptable scope;
    private final int pid;
    private final SignalHandlers handlers;

    /** The ROM's signal dispatcher ({@code internal/kernel.onSignal}). */
    @FunctionalInterface
    interface SignalHandlers {
        /**
         * A function running the listeners of {@code signal} in {@code pid}, without arguments and interpreted (so that
         * {@link EventLoop#post} can enter it and the listeners may block), or {@code null} if there is no dispatcher.
         */
        @Nullable Callable handler(Context cx, int pid, Signal signal);
    }

    RhinoProcess(EventLoop loop, Scriptable scope, int pid, SignalHandlers handlers) {
        this.loop = loop;
        this.scope = scope;
        this.pid = pid;
        this.handlers = handlers;
    }

    /** The error a signal ends a process with: {@code Error(message)} with the signal's name under {@value SIGNAL_PROPERTY}. */
    static Scriptable signalError(Context cx, Scriptable scope, Signal signal) {
        var error = EventLoop.newError(cx, scope, "Error", signal.message());
        ScriptableObject.defineProperty(error, SIGNAL_PROPERTY, signal.name(), ScriptableObject.DONTENUM);
        return error;
    }

    @Override
    public boolean terminate(Signal signal) {
        return fail(signalError(Context.getCurrentContext(), scope, signal));
    }

    private boolean fail(Scriptable error) {
        var thread = loop.threadOfPid(pid);
        if (thread == null) return false;
        loop.failThread(thread, error);
        // Ending the calling process itself: unwind the calling code too, as process.exit() does.
        if (loop.currentPid() == pid) throw new JavaScriptException(error, null, 0);
        return true;
    }

    @Override
    public void stop() {
        var thread = loop.threadOfPid(pid);
        if (thread != null) loop.suspend(thread);
    }

    @Override
    public void resume() {
        var thread = loop.threadOfPid(pid);
        if (thread != null) loop.resumeThread(thread);
    }

    @Override
    public void signal(Signal signal) {
        var thread = loop.threadOfPid(pid);
        if (thread == null) return;
        var handler = handlers.handler(Context.getCurrentContext(), pid, signal);
        if (handler != null) loop.post(thread, handler);
    }

    /**
     * On Rhino the computer-wide {@link TimeoutState} is the watchdog (the safepoint aborts whatever runs); this ends
     * only this process, with the same message, for the kernel's {@link dev.averagewebdev.ccrhino.core.kernel.Watchdog}.
     */
    @Override
    public void interrupt() {
        fail(EventLoop.newError(Context.getCurrentContext(), scope, "Error", TimeoutState.ABORT_MESSAGE));
    }

    @Override
    public boolean close() {
        return terminate(Signal.SIGKILL);
    }
}
