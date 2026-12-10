// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * A failure in native code as a language-neutral structure: an error name, a message and extra fields (e.g.
 * {@code code}). {@link #of(Throwable, String)} is the one place where a Java {@link Throwable} becomes such an error;
 * a language binding only turns the structure into its language's error. No Java class name or message gets out.
 *
 * @param name    The error's kind ({@code Error}, {@code TypeError}, {@code RangeError}, …).
 * @param message The message.
 * @param fields  Extra fields, without {@code name}.
 */
record NativeError(String name, String message, Map<String, ?> fields) {
    private static final Logger LOG = LoggerFactory.getLogger(NativeError.class);

    static final String INTERNAL_MESSAGE = HostMachine.INTERNAL_MESSAGE;
    static final String STACK_OVERFLOW_MESSAGE = "Maximum call stack size exceeded";

    static NativeError of(String name, String message) {
        return new NativeError(name, message, Map.of());
    }

    /** A failure a native method reported on purpose. */
    static NativeError of(ScriptException e) {
        var properties = e.getProperties();
        var name = properties.get("name") instanceof String n ? n : "Error";
        Map<String, ?> fields = properties;
        if (properties.containsKey("name")) {
            var copy = new HashMap<String, Object>(properties);
            copy.remove("name");
            fields = copy;
        }
        return new NativeError(name, e.getMessage() != null ? e.getMessage() : "Unknown error", fields);
    }

    /**
     * Map a throwable from native code ({@code where} names it for the log).
     *
     * @return The error, or {@code null} if the throwable belongs to the engine and must pass through unchanged.
     */
    static @Nullable NativeError of(Throwable e, String where) {
        if (e instanceof ScriptException script) return of(script);
        if (passesThrough(e)) return null;
        if (e instanceof StackOverflowError) return of("RangeError", STACK_OVERFLOW_MESSAGE);
        LOG.error("Unexpected exception in {}", where, e);
        return of("Error", INTERNAL_MESSAGE);
    }

    /**
     * Whether a throwable is the engine's own (an interrupt, a cancel, a guest error from a callback, a process that
     * ended itself) or a fatal VM error: those pass through every native call unchanged.
     */
    static boolean passesThrough(Throwable e) {
        if (e instanceof HostProcess.Ended) return true;
        if (e instanceof VirtualMachineError && !(e instanceof StackOverflowError)) return true;
        var name = e.getClass().getName();
        return name.startsWith("org.graalvm.") || name.startsWith("com.oracle.");
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(Throwable e) throws T {
        throw (T) e;
    }
}
