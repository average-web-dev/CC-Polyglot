// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.conformance.ConformanceCase;
import dev.averagewebdev.ccpolyglot.conformance.ConformanceLanguage;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * JS's programs for the conformance suite: the compiled TypeScript of {@code src/test/ts/conformance} (one file per
 * case, or per group of cases that differ only in an argument; {@code lib.js} is shared). JS has no case it declares
 * not applicable.
 */
public final class JsConformance implements ConformanceLanguage {
    private static final String DIRECTORY = ComputerBootstrap.fixtures() + "/conformance";
    private static final Set<ConformanceCase> VALUES = Set.of(
        ConformanceCase.VALUE_ABSENT, ConformanceCase.VALUE_BOOL, ConformanceCase.VALUE_INT, ConformanceCase.VALUE_FLOAT,
        ConformanceCase.VALUE_TEXT, ConformanceCase.VALUE_BYTES, ConformanceCase.VALUE_LIST, ConformanceCase.VALUE_MAP,
        ConformanceCase.VALUE_NESTED);
    private static final Set<ConformanceCase> ERRORS = Set.of(
        ConformanceCase.ERROR_GENERAL, ConformanceCase.ERROR_ARGUMENT_TYPE, ConformanceCase.ERROR_ARGUMENT_VALUE,
        ConformanceCase.ERROR_ARGUMENT_RANGE, ConformanceCase.ERROR_STATE, ConformanceCase.ERROR_IO,
        ConformanceCase.ERROR_PERMISSION, ConformanceCase.ERROR_NOT_FOUND, ConformanceCase.ERROR_LIMIT,
        ConformanceCase.ERROR_UNSUPPORTED);

    private @Nullable Map<String, byte[]> files;

    @Override
    public String id() {
        return JsProvider.ID;
    }

    @Override
    public synchronized Map<String, byte[]> files() {
        if (files != null) return files;
        var url = Objects.requireNonNull(JsConformance.class.getClassLoader().getResource(DIRECTORY),
            "Missing " + DIRECTORY + " (:core:transpileTestTypeScript)");
        var found = new HashMap<String, byte[]>();
        try (var paths = Files.list(Path.of(url.toURI()))) {
            for (var path : paths.toList()) {
                var name = path.getFileName().toString();
                if (name.endsWith(".js")) found.put(name, Files.readAllBytes(path));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
        return files = Map.copyOf(found);
    }

    @Override
    public @Nullable Answer answer(ConformanceCase conformanceCase) {
        String file;
        if (VALUES.contains(conformanceCase)) {
            file = "value.js";
        } else if (ERRORS.contains(conformanceCase)) {
            file = "error.js";
        } else {
            file = conformanceCase.id() + ".js";
        }
        return files().containsKey(file) ? new Program(file) : null;
    }
}
