// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jspecify.annotations.Nullable;

/**
 * A function of the calling script, taken as the last parameter of a {@link ScriptFunction}: native code calls it
 * later, once, with one value. The value has the same form as a function's result (a record for several values). The
 * call may be made from any thread: it runs as a task of the process that passed the function, which stays alive
 * until the callback was called or {@linkplain #close() closed}.
 * <p>
 * A language binding may build its own conventions on top in script code (Node's {@code (err, value)} callbacks are
 * made by the ROM, never by Java).
 *
 * @param <T> The type of the value the function is called with; {@link Void} for none.
 */
public interface ScriptCallback<T> {
    /**
     * Call the function with {@code value}. Only the first call (or {@link #close()}) counts; later ones are ignored.
     *
     * @param value The value to pass; {@code null} for none.
     */
    void call(@Nullable T value);

    /** Release the function without calling it, so the process may end. Does nothing after {@link #call}. */
    void close();
}
