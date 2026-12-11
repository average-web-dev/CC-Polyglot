// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;

import java.util.List;
import java.util.Objects;
import java.util.Map;

/**
 * What a {@link LanguageRuntime} starts: a process the kernel has created, and the program it runs.
 *
 * @param pid         The process, created in the kernel and not started yet.
 * @param program     The program's absolute path on the computer, which the registry resolved the runtime for.
 * @param argv        The command line ({@code argv[0]} is the program's name as it was called).
 * @param cwd         The working directory.
 * @param environment The environment variables.
 * @param stdin       Where the process reads its input from.
 * @param stdout      Where its output goes.
 * @param stderr      Where its errors go.
 * @param data        What its parent hands it beyond that, opaque to the kernel and only read by the runtime of the
 *                    same language; {@link dev.averagewebdev.ccpolyglot.api.scripting.value.Absent} if nothing.
 * @param limits      The resource limits of the process.
 */
public record StartRequest(
    int pid, String program, List<String> argv, String cwd, Map<String, String> environment,
    Stdio stdin, Stdio stdout, Stdio stderr, ScriptValue data, ResourceLimits limits
) {
    public StartRequest {
        argv = List.copyOf(argv);
        environment = Map.copyOf(environment);
        Objects.requireNonNull(data, "data");
    }
}
