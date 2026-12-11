// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.conformance;

import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProviders;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.jspecify.annotations.Nullable;
import org.opentest4j.AssertionFailedError;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The conformance suite (Phase 19.8): every case of {@link ConformanceCase} for every language the registry knows
 * ({@link LanguageProviders#installed()}), each in a computer of its own ({@link CaseRun}). A language brings its
 * programs through a {@link ConformanceLanguage}; a language without one, or a case it supplies nothing for, fails.
 * A case the language declares {@linkplain ConformanceLanguage.NotApplicable not applicable} is skipped with its
 * reason. A new language counts as done when it passes.
 */
class ConformanceSuite {
    /** Where a language's files are put on the computer. */
    static final String DIRECTORY = "conformance";

    @TestFactory
    Stream<DynamicNode> languages() {
        var supplied = new HashMap<String, ConformanceLanguage>();
        for (var language : ServiceLoader.load(ConformanceLanguage.class)) supplied.put(language.id(), language);

        var providers = LanguageProviders.installed();
        assertTrue(providers.size() >= 2, "the suite runs over JS and the test language at least: " + providers);
        var nodes = new ArrayList<DynamicNode>();
        for (var provider : providers) nodes.add(language(provider, supplied.get(provider.id())));
        return nodes.stream();
    }

    private static DynamicNode language(LanguageProvider provider, @Nullable ConformanceLanguage language) {
        if (language == null) {
            return DynamicTest.dynamicTest(provider.id(), () -> fail("The language " + provider.id()
                + " has no ConformanceLanguage (META-INF/services/" + ConformanceLanguage.class.getName() + ")"));
        }
        Map<String, byte[]> files = language.files();
        var tests = new ArrayList<DynamicNode>();
        for (var conformanceCase : ConformanceCase.values()) {
            tests.add(DynamicTest.dynamicTest(conformanceCase.id(), () -> run(language, files, conformanceCase)));
        }
        return DynamicContainer.dynamicContainer(provider.id(), tests);
    }

    private static void run(ConformanceLanguage language, Map<String, byte[]> files, ConformanceCase conformanceCase) throws Exception {
        switch (language.answer(conformanceCase)) {
            case null -> fail("The language " + language.id() + " supplies no program for " + conformanceCase.id());
            case ConformanceLanguage.NotApplicable(var reason) -> Assumptions.abort("Not applicable to " + language.id() + ": " + reason);
            case ConformanceLanguage.Program(var path) -> {
                assertTrue(files.containsKey(path), "the program " + path + " is one of the language's files");
                try (var run = new CaseRun(files, path)) {
                    conformanceCase.drive(run);
                }
            }
        }
    }

    /** A language that supplies nothing. */
    private static final ConformanceLanguage NOTHING = new ConformanceLanguage() {
        @Override
        public String id() {
            return "nothing";
        }

        @Override
        public Map<String, byte[]> files() {
            return Map.of();
        }

        @Override
        public ConformanceLanguage.@Nullable Answer answer(ConformanceCase conformanceCase) {
            return null;
        }
    };

    @Test
    void a_missing_case_fails() {
        assertThrows(AssertionFailedError.class, () -> run(NOTHING, Map.of(), ConformanceCase.VALUE_INT));
    }

    @Test
    void a_language_without_programs_fails() {
        var provider = LanguageProviders.installed().getFirst();
        var node = assertInstanceOf(DynamicTest.class, language(provider, null));
        assertThrows(AssertionFailedError.class, () -> node.getExecutable().execute());
    }
}
