// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A snapshot of a process ({@code system.processes()}, {@code ps}).
 *
 * @param pid       The process id (0: the root process).
 * @param ppid      The process that started it.
 * @param pgid      Its process group.
 * @param sid       Its session.
 * @param argv      The command line.
 * @param cwd       The working directory.
 * @param tty       The controlling TTY's id, or {@code null}.
 * @param startTime When it was created, in milliseconds since the epoch.
 * @param state     {@code running} or {@code stopped}.
 * @param service   The service it runs as, or {@code null}.
 */
public record ProcessInfo(
    int pid, int ppid, int pgid, int sid, List<String> argv, String cwd, @Nullable Integer tty, long startTime,
    String state, @Nullable String service
) {
}
