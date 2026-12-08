// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package bench;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps module paths to files: {@code /rom/...} to the ROM directory, {@code /bench/...} to the workloads,
 * {@code /babel-helpers} to the generated helpers. File contents are cached, so disk I/O is not part of a measurement.
 */
public final class Sources {
    private final Path romRoot;
    private final Path workloads;
    private final Path helpers;
    private final ConcurrentHashMap<String, Optional<String>> cache = new ConcurrentHashMap<>();

    public Sources(Path romRoot, Path workloads, Path helpers) {
        this.romRoot = romRoot;
        this.workloads = workloads;
        this.helpers = helpers;
    }

    /** Every module path this instance can serve (ROM files, workloads, the helpers), for ahead-of-time compilation. */
    public java.util.List<String> allModulePaths() throws IOException {
        var paths = new java.util.ArrayList<String>();
        try (var files = Files.walk(romRoot)) {
            for (var file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".js")).sorted()::iterator) {
                var rel = romRoot.relativize(file).toString().replace('\\', '/');
                var path = "/" + rel.substring(0, rel.length() - 3);
                paths.add(path);
                // require('/rom/lib/x') resolves to x/index.js
                if (path.endsWith("/index")) paths.add(path.substring(0, path.length() - "/index".length()));
            }
        }
        try (var files = Files.list(workloads)) {
            for (var file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".js")).sorted()::iterator) {
                var name = file.getFileName().toString();
                paths.add("/bench/" + name.substring(0, name.length() - 3));
            }
        }
        paths.add("/babel-helpers");
        return paths;
    }

    /** The source of the module at {@code path}, or null if there is none. */
    public String read(String path) {
        return cache.computeIfAbsent(path, this::load).orElse(null);
    }

    private Optional<String> load(String path) {
        Path file;
        if (path.equals("/babel-helpers")) {
            file = helpers;
        } else if (path.startsWith("/bench/")) {
            file = workloads.resolve(path.substring("/bench/".length()) + ".js");
        } else {
            var base = romRoot.resolve(path.substring(1));
            file = base.resolveSibling(base.getFileName() + ".js");
            if (!Files.isRegularFile(file)) file = base.resolve("index.js");
        }
        if (!Files.isRegularFile(file)) return Optional.empty();
        try {
            var text = Files.readString(file);
            // The helpers file is a script whose value is the exports object (JSBabelHelpers runs it as a Script).
            return Optional.of(file.equals(helpers) ? "module.exports = " + text.replaceFirst("^//[^\n]*\n", "") : text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
