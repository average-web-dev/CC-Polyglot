// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.modules;

import org.graalvm.polyglot.Source;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The sources of CommonJS modules, wrapped in their module function. GraalJS parses a source once per shared
 * {@link JsContexts#engine() engine} and reuses the parse for every equal source in any context, but only while some
 * {@link Source} equal to it is still reachable. The ROM's modules are therefore kept here for the life of the JVM, so
 * a new process never parses the ROM again (Phase 18.3); other modules are left to GraalJS's own cache.
 */
public final class ModuleSources {
    /** The module function's header is on the first source line, so line numbers in errors match the file. */
    private static final String HEADER = "(function (module, exports, require, __filename, __dirname) {";
    private static final String FOOTER = "\n})";

    private record Entry(String text, Source source) {
    }

    // ROM path -> the last text read there and its source. A path whose text changed (a ROM directory in development,
    // -Dcc-polyglot.rom-dir) gets a new entry; the ROM is finite, so the map is too.
    private static final ConcurrentHashMap<String, Entry> ROM = new ConcurrentHashMap<>();

    /** Whether ROM sources are kept (off only to measure the difference, {@code GraalJSStartBenchmark}). */
    public static volatile boolean keepRom = true;
    /** Whether every source is made unique, so nothing is shared (only to measure the cost of parsing). */
    public static volatile boolean unshared = false;
    private static final java.util.concurrent.atomic.AtomicLong SALT = new java.util.concurrent.atomic.AtomicLong();

    private ModuleSources() {
    }

    /**
     * The source of the module at {@code path} whose file holds {@code text}.
     *
     * @param rom Whether the file is on the ROM mount (read-only, the same for every computer).
     */
    public static Source module(String path, String text, boolean rom) {
        if (!rom || !keepRom || unshared) return build(path, text);
        var entry = ROM.get(path);
        if (entry != null && entry.text().equals(text)) return entry.source();
        var source = build(path, text);
        ROM.put(path, new Entry(text, source));
        return source;
    }

    private static Source build(String path, String text) {
        var footer = unshared ? FOOTER + "//" + SALT.incrementAndGet() : FOOTER;
        return Source.newBuilder("js", HEADER + text + footer, path).buildLiteral();
    }

    /** The kept source of the ROM module at {@code path} (tests). */
    public static @Nullable Source kept(String path) {
        var entry = ROM.get(path);
        return entry == null ? null : entry.source();
    }
}
