// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * The outcome of an action in the world (D9), as the return type of a {@link ScriptFunction}: the action was
 * {@linkplain #done(Object) done}, or there was {@linkplain #nothing(Object, String) nothing to do}. Both carry the
 * value the caller gets (a detail, {@code true} / {@code false}, a count). An action that <em>failed</em> is not an
 * outcome: it throws a {@link ScriptException} with a {@link ScriptError#state(String, String) STATE error and a code}.
 * <p>
 * Each language binding renders the three cases in its own way. JavaScript returns the value in both outcomes (a
 * {@code /promises} call resolves with it) and throws (rejects with) the failure, so a mining loop needs no
 * {@code try}. A Lua binding returns the value for {@code done}, {@code false} and the reason for {@code nothing},
 * and {@code false} and the message for a failure, as CC does.
 *
 * <pre>{@code
 * @ScriptFunction
 * public final Outcome<Boolean> dig() throws ScriptException {
 *     if (nothingThere) return Outcome.nothing(false, "Nothing to dig here");
 *     if (unbreakable) throw ScriptError.state("ERR_TURTLE_UNBREAKABLE", "Cannot break unbreakable block").exception();
 *     return Outcome.done(true);
 * }
 * }</pre>
 *
 * @param <T> The type of the value.
 */
public sealed interface Outcome<T> {
    /** The value the caller gets. */
    @Nullable T value();

    /**
     * The action was done.
     *
     * @param value The value the caller gets.
     * @param <T>   The type of the value.
     */
    record Done<T>(@Nullable T value) implements Outcome<T> {
    }

    /**
     * There was nothing to do: not an error.
     *
     * @param value  The value the caller gets ({@code false}, {@code null}, {@code 0}).
     * @param reason Why there was nothing to do, in CC's words ("Nothing to dig here"), for bindings that report it.
     * @param <T>    The type of the value.
     */
    record Nothing<T>(@Nullable T value, String reason) implements Outcome<T> {
        public Nothing {
            Objects.requireNonNull(reason, "reason");
        }
    }

    static <T> Outcome<T> done(@Nullable T value) {
        return new Done<>(value);
    }

    static <T> Outcome<T> nothing(@Nullable T value, String reason) {
        return new Nothing<>(value, reason);
    }
}
