// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.test;

import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The programs of the test language, by their path on the computer (the same for every computer). */
public final class TestPrograms {
    /** A program: what it does, through its process. */
    @FunctionalInterface
    public interface Program {
        /** @return The exit code. */
        int run(TestProcess process) throws Exception;
    }

    private static final Map<String, Program> PROGRAMS = new ConcurrentHashMap<>();

    private TestPrograms() {
    }

    /** Run {@code program} for the file at {@code path} (which must exist on the computer for a shell to find it). */
    public static void register(String path, Program program) {
        PROGRAMS.put(path, program);
    }

    static @Nullable Program get(String path) {
        return PROGRAMS.get(path);
    }
}
