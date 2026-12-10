// Copyright Daniel Ratcliffe, 2011-2022. This API may be redistributed unmodified and in full only.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.api.turtle;

import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * Used to indicate the result of executing a turtle command: it was done, there was nothing to do, or it failed in
 * the world. A script sees these as the scripting API's {@code Outcome} (D9): the value of a command that was done
 * or had nothing to do, and an error with a {@linkplain #getErrorCode() code} for a failure.
 *
 * @see TurtleCommand#execute(ITurtleAccess)
 * @see ITurtleUpgrade#useTool(ITurtleAccess, TurtleSide, TurtleVerb, Direction)
 */
public final class TurtleCommandResult {
    private static final TurtleCommandResult EMPTY_SUCCESS = new TurtleCommandResult(Kind.SUCCESS, null, null, null);
    private static final TurtleCommandResult EMPTY_FAILURE = new TurtleCommandResult(Kind.FAILURE, null, null, null);

    private enum Kind {
        SUCCESS,
        NOTHING,
        FAILURE,
    }

    /**
     * Create a successful command result with no result. A script gets {@code true}.
     *
     * @return A successful command result with no values.
     */
    public static TurtleCommandResult success() {
        return EMPTY_SUCCESS;
    }

    /**
     * Create a successful command result with the given result values. A script gets the first value.
     *
     * @param results The results of executing this command.
     * @return A successful command result with the given values.
     */
    public static TurtleCommandResult success(@Nullable Object[] results) {
        if (results == null || results.length == 0) return EMPTY_SUCCESS;
        return new TurtleCommandResult(Kind.SUCCESS, null, null, results);
    }

    /**
     * There was nothing to do ("Nothing to dig here"): not an error. A script gets {@code false}.
     *
     * @param reason Why there was nothing to do.
     * @return A command result with nothing done.
     */
    public static TurtleCommandResult nothing(String reason) {
        return new TurtleCommandResult(Kind.NOTHING, null, reason, new Object[]{ false });
    }

    /**
     * There was nothing to do: not an error. A script gets {@code value} ({@code 0} items moved, {@code null} for no
     * block).
     *
     * @param value  The value a script gets.
     * @param reason Why there was nothing to do.
     * @return A command result with nothing done.
     */
    public static TurtleCommandResult nothing(@Nullable Object value, String reason) {
        return new TurtleCommandResult(Kind.NOTHING, null, reason, new Object[]{ value });
    }

    /**
     * The command does not apply: an upgrade that does not do this {@link TurtleVerb}, a detect or compare that says
     * "no". The caller decides what that means; it never reaches a script on its own.
     *
     * @return A failed command result with no message.
     */
    public static TurtleCommandResult failure() {
        return EMPTY_FAILURE;
    }

    /**
     * The command failed in the world: a script gets an error with this code ({@code ERR_TURTLE_OBSTRUCTED},
     * {@code ERR_TURTLE_TOOL}, …) and message.
     *
     * @param code    The error's code.
     * @param message The error message to provide.
     * @return A failed command result.
     */
    public static TurtleCommandResult failure(String code, String message) {
        return new TurtleCommandResult(Kind.FAILURE, code, message, null);
    }

    private final Kind kind;
    private final @Nullable String errorCode;
    private final @Nullable String errorMessage;
    private final @Nullable Object @Nullable [] results;

    private TurtleCommandResult(Kind kind, @Nullable String errorCode, @Nullable String errorMessage, @Nullable Object @Nullable [] results) {
        this.kind = kind;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.results = results;
    }

    /**
     * Determine whether the command executed successfully.
     *
     * @return If the command was successful.
     */
    public boolean isSuccess() {
        return kind == Kind.SUCCESS;
    }

    /**
     * Determine whether there was nothing to do.
     *
     * @return If the command had nothing to do.
     */
    public boolean isNothing() {
        return kind == Kind.NOTHING;
    }

    /**
     * Determine whether the command failed.
     *
     * @return If the command failed.
     */
    public boolean isFailure() {
        return kind == Kind.FAILURE;
    }

    /**
     * Get the code of a failure.
     *
     * @return The failure's code, or {@code null} if it was no failure or has none.
     */
    public @Nullable String getErrorCode() {
        return errorCode;
    }

    /**
     * Get the error message of a failure, or the reason why there was nothing to do.
     *
     * @return The command's error message, or {@code null} if it was a success.
     */
    @Nullable
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * Get the resulting values of this command result.
     *
     * @return The command's result (the value of "nothing to do"), or {@code null} if it was a failure.
     */
    public @Nullable Object @Nullable [] getResults() {
        return results;
    }
}
