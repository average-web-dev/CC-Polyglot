// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import org.jspecify.annotations.Nullable;

/**
 * The signals a process can be sent (#68), with their numbers on Linux, Node's names, the message a shell prints for
 * a process one ended, and their default action.
 */
public enum Signal {
    SIGHUP(1, "Hangup", Action.TERMINATE),
    SIGINT(2, "Interrupted", Action.TERMINATE),
    SIGQUIT(3, "Quit", Action.TERMINATE),
    SIGKILL(9, "Killed", Action.TERMINATE),
    SIGUSR1(10, "User defined signal 1", Action.TERMINATE),
    SIGUSR2(12, "User defined signal 2", Action.TERMINATE),
    SIGPIPE(13, "Broken pipe", Action.TERMINATE),
    SIGTERM(15, "Terminated", Action.TERMINATE),
    SIGCONT(18, "Continued", Action.CONTINUE),
    SIGSTOP(19, "Stopped (signal)", Action.STOP),
    SIGTSTP(20, "Stopped", Action.STOP);

    /** What a signal does to a process that does not listen to it. */
    public enum Action {
        /** End the process at once, exit code 128 + the number. */
        TERMINATE,
        /** Stop the process until {@link #SIGCONT}. */
        STOP,
        /** Continue a stopped process (it runs its listeners too). */
        CONTINUE,
    }

    private static final Signal[] VALUES = values();

    private final int number;
    private final String message;
    private final Action action;

    Signal(int number, String message, Action action) {
        this.number = number;
        this.message = message;
        this.action = action;
    }

    public int number() {
        return number;
    }

    public String message() {
        return message;
    }

    public Action action() {
        return action;
    }

    /** Whether a process can listen to it ({@link Kernel#catchSignal}): all but {@code SIGKILL} and {@code SIGSTOP}. */
    public boolean catchable() {
        return this != SIGKILL && this != SIGSTOP;
    }

    /** The exit code of a process this signal ended: 128 + the number. */
    public int exitCode() {
        return 128 + number;
    }

    /** The signal with this number, or {@code null}. */
    public static @Nullable Signal ofNumber(int number) {
        for (var signal : VALUES) if (signal.number == number) return signal;
        return null;
    }

    /** The signal with this name ({@code SIGTERM}), or {@code null}. */
    public static @Nullable Signal ofName(String name) {
        for (var signal : VALUES) if (signal.name().equals(name)) return signal;
        return null;
    }
}
