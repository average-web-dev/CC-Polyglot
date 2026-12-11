// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import org.jspecify.annotations.Nullable;

/**
 * One standard stream of a process to start ({@link StartRequest}): what it reads from or writes to. Every runtime
 * understands the same descriptors, so processes of different languages share TTYs, pipes and files.
 */
public sealed interface Stdio {
    /**
     * A TTY, by its native id.
     *
     * @param tty The TTY's id.
     */
    record Tty(int tty) implements Stdio {
    }

    /**
     * An end of a native pipe ({@code core.tty.Pipe}, by its id): the read end for stdin, the write end for stdout and
     * stderr.
     *
     * @param pipe The pipe's id.
     */
    record Pipe(int pipe) implements Stdio {
    }

    /**
     * A file on the computer.
     *
     * @param path    Its absolute path.
     * @param mode    How it is opened.
     * @param maxSize For {@link FileMode#APPEND}: the size the file is cut back to, or {@code null} for no limit.
     */
    record File(String path, FileMode mode, @Nullable Long maxSize) implements Stdio {
    }

    /** No stream: reads find the end at once, writes go nowhere. */
    record None() implements Stdio {
    }

    /** How a {@link File} is opened. */
    enum FileMode {
        /** Read from the start. */
        READ,
        /** Write from the start; the file is emptied first. */
        WRITE,
        /** Write at the end. */
        APPEND,
    }
}
