// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.conformance.ConformanceCase;
import dev.averagewebdev.ccpolyglot.conformance.ConformanceLanguage;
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
 * Lua's programs for the conformance suite: {@code conformance/*.lua} next to this class (one file per case, or per
 * group of cases that differ only in an argument). Lua has no loader for its own files before CraftOS (20.2), so
 * {@code lib.lua}, what they share, is put in front of each program.
 */
public final class LuaConformance implements ConformanceLanguage {
    private static final String DIRECTORY = "conformance";
    private static final String LIBRARY = "lib.lua";
    private static final Set<ConformanceCase> VALUES = Set.of(
        ConformanceCase.VALUE_ABSENT, ConformanceCase.VALUE_BOOL, ConformanceCase.VALUE_INT, ConformanceCase.VALUE_FLOAT,
        ConformanceCase.VALUE_TEXT, ConformanceCase.VALUE_BYTES, ConformanceCase.VALUE_LIST, ConformanceCase.VALUE_MAP,
        ConformanceCase.VALUE_NESTED);
    private static final Set<ConformanceCase> ERRORS = Set.of(
        ConformanceCase.ERROR_GENERAL, ConformanceCase.ERROR_ARGUMENT_TYPE, ConformanceCase.ERROR_ARGUMENT_VALUE,
        ConformanceCase.ERROR_ARGUMENT_RANGE, ConformanceCase.ERROR_STATE, ConformanceCase.ERROR_IO,
        ConformanceCase.ERROR_PERMISSION, ConformanceCase.ERROR_NOT_FOUND, ConformanceCase.ERROR_LIMIT,
        ConformanceCase.ERROR_UNSUPPORTED);
    private static final Map<ConformanceCase, String> NOT_APPLICABLE = Map.of(
        ConformanceCase.VALUE_INDEX, "waits for LuaBridge's index base 1 (20.L step 6), which brings value.index.lua",
        ConformanceCase.LIMIT_BUFFER, "Lua has no binary buffers: bytes are strings (limit.string)",
        ConformanceCase.WATCHDOG_HARD, "Lua code cannot go on after the watchdog's first step: the interrupt passes pcall, "
            + "and Lua has no exit hooks to spin in");

    private @Nullable Map<String, byte[]> files;

    @Override
    public String id() {
        return LuaProvider.ID;
    }

    @Override
    public synchronized Map<String, byte[]> files() {
        if (files != null) return files;
        var url = Objects.requireNonNull(LuaConformance.class.getResource(DIRECTORY), "Missing " + DIRECTORY);
        var found = new HashMap<String, byte[]>();
        try {
            var directory = Path.of(url.toURI());
            var library = Files.readAllBytes(directory.resolve(LIBRARY));
            try (var paths = Files.list(directory)) {
                for (var path : paths.toList()) {
                    var name = path.getFileName().toString();
                    if (!name.endsWith(".lua") || name.equals(LIBRARY)) continue;
                    var program = Files.readAllBytes(path);
                    var joined = new byte[library.length + program.length];
                    System.arraycopy(library, 0, joined, 0, library.length);
                    System.arraycopy(program, 0, joined, library.length, program.length);
                    found.put(name, joined);
                }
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
        var reason = NOT_APPLICABLE.get(conformanceCase);
        if (reason != null) return new NotApplicable(reason);
        String file;
        if (VALUES.contains(conformanceCase)) {
            file = "value.lua";
        } else if (ERRORS.contains(conformanceCase)) {
            file = "error.lua";
        } else {
            file = conformanceCase.id() + ".lua";
        }
        return files().containsKey(file) ? new Program(file) : null;
    }
}
