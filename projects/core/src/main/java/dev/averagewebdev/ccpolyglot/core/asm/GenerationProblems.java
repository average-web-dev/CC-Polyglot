// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Why a {@code @ScriptFunction} could not be generated. Logged, so that one broken method (of an addon, say) does not
 * take its class down at run time, and kept, so that a test over every script class ({@code ScriptFunctionsTest})
 * fails with the reason.
 */
final class GenerationProblems {
    private static final Logger LOG = LoggerFactory.getLogger(GenerationProblems.class);
    private static final Map<Method, String> PROBLEMS = new ConcurrentHashMap<>();

    private GenerationProblems() {
    }

    /** Report why {@code method} cannot be generated. */
    static void report(Member method, String reason) {
        LOG.error("Cannot generate {}.{}: {}", method.getDeclaringClass().getName(), method.getName(), reason);
        if (method instanceof Method m) PROBLEMS.putIfAbsent(m, reason);
    }

    /** Why {@code method} could not be generated, if it was reported. */
    static @Nullable String of(Method method) {
        return PROBLEMS.get(method);
    }
}
