// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Every gametest class of the test mod is registered in {@code TestHooks}: the loaders' own discovery is bypassed, so a
 * class missing from its list never runs, and its tests pass silently.
 * <p>
 * The test mod is not on this project's test classpath, so its sources are read: a top-level class that is not private,
 * in a file with {@code @GameTest} methods, must be named in {@code TestHooks} as {@code Name::class.java}.
 */
class GameTestRegistrationTest {
    private static final Path GAMETESTS = Path.of("src/testMod/kotlin/dev/averagewebdev/ccpolyglot/gametest");
    private static final Pattern REGISTERED = Pattern.compile("\\b(\\w+)::class\\.java");
    private static final Pattern TOP_LEVEL_CLASS = Pattern.compile("(?m)^((?:\\w+ )*)(?:class|object) (\\w+)");

    @Test
    void everyGameTestClassIsRegistered() throws IOException {
        var registered = new HashSet<String>();
        var hooks = REGISTERED.matcher(Files.readString(GAMETESTS.resolve("core/TestHooks.kt")));
        while (hooks.find()) registered.add(hooks.group(1));
        assertFalse(registered.isEmpty(), "TestHooks names no test classes: has it moved?");

        var classes = new TreeSet<String>();
        try (var files = Files.walk(GAMETESTS)) {
            for (var file : files.filter(f -> f.toString().endsWith(".kt")).toList()) {
                var source = Files.readString(file);
                if (!source.contains("@GameTest")) continue;
                var declared = TOP_LEVEL_CLASS.matcher(source);
                while (declared.find()) {
                    if (!declared.group(1).contains("private")) classes.add(declared.group(2));
                }
            }
        }
        assertFalse(classes.isEmpty(), "No gametest classes found under " + GAMETESTS.toAbsolutePath());

        var missing = new TreeSet<>(classes);
        missing.removeAll(registered);
        assertEquals(new TreeSet<String>(), missing, "Gametest classes missing from TestHooks.testClasses (they never run)");
    }
}
