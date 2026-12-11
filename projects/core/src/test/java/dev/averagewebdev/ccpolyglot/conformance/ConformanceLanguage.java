// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.conformance;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * What a language brings to the {@link ConformanceSuite}: a program for every {@link ConformanceCase}. Found through
 * {@link java.util.ServiceLoader} (the test resources' {@code META-INF/services}); every installed
 * {@link dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider} must have one, under its id.
 */
public interface ConformanceLanguage {
    /** The id of the language ({@link dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider#id()}). */
    String id();

    /**
     * The files the language's programs need on the computer, by their path below {@link ConformanceSuite#DIRECTORY}
     * (the programs themselves and anything they share).
     */
    Map<String, byte[]> files();

    /**
     * What the language does for {@code conformanceCase}.
     *
     * @return The program, a declaration that the case does not apply (with its reason), or {@code null} if the
     * language supplies nothing for it, which fails the case.
     */
    @Nullable Answer answer(ConformanceCase conformanceCase);

    /** A language's answer to a case. */
    sealed interface Answer {
    }

    /**
     * The program that meets the case.
     *
     * @param path Its path below {@link ConformanceSuite#DIRECTORY}, one of {@link #files()}.
     */
    record Program(String path) implements Answer {
    }

    /**
     * The case's premise does not exist in the language (it has no guest code to escape from, no functions of its own,
     * …). The suite shows the case as skipped, with the reason.
     *
     * @param reason Why.
     */
    record NotApplicable(String reason) implements Answer {
    }
}
