// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one place where a Java {@link Throwable} from native code becomes a language-neutral {@link ScriptError}: a
 * {@link ScriptException} carries its own, a stack overflow is a {@link ScriptError.Kind#LIMIT} error, and anything
 * else an {@link ScriptError.Kind#INTERNAL} error with a fixed message (logged here). A language binding only turns
 * the structure into its language's error, so no Java class name or Java message gets out.
 */
public final class NativeError {
    private static final Logger LOG = LoggerFactory.getLogger(NativeError.class);

    public static final String INTERNAL_MESSAGE = HostMachine.INTERNAL_MESSAGE;
    public static final String STACK_OVERFLOW_MESSAGE = "Maximum call stack size exceeded";

    public static final ScriptError INTERNAL = ScriptError.of(ScriptError.Kind.INTERNAL, INTERNAL_MESSAGE);
    public static final ScriptError STACK_OVERFLOW = ScriptError.of(ScriptError.Kind.LIMIT, STACK_OVERFLOW_MESSAGE);

    private NativeError() {
    }

    /** A failure a native method reported on purpose. */
    public static ScriptError of(ScriptException e) {
        return e.getError();
    }

    /**
     * Map a throwable from native code ({@code where} names it for the log).
     *
     * @return The error, or {@code null} if the throwable belongs to the engine and must pass through unchanged.
     */
    public static @Nullable ScriptError of(Throwable e, String where) {
        if (e instanceof ScriptException script) return of(script);
        if (passesThrough(e)) return null;
        if (e instanceof StackOverflowError) return STACK_OVERFLOW;
        LOG.error("Unexpected exception in {}", where, e);
        return INTERNAL;
    }

    /**
     * Whether a throwable is the engine's own (an interrupt, a cancel, a guest error from a callback, a process that
     * ended itself) or a fatal VM error: those pass through every native call unchanged.
     */
    public static boolean passesThrough(Throwable e) {
        if (e instanceof HostProcess.Ended) return true;
        if (e instanceof VirtualMachineError && !(e instanceof StackOverflowError)) return true;
        var name = e.getClass().getName();
        return name.startsWith("org.graalvm.") || name.startsWith("com.oracle.");
    }

    @SuppressWarnings("unchecked")
    public static <T extends Throwable> RuntimeException sneaky(Throwable e) throws T {
        throw (T) e;
    }
}
