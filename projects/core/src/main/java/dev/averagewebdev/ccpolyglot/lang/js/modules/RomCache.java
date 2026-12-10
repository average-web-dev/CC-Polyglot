// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.modules;

import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * What the module loader learnt about the ROM's files, for every process of every computer whose ROM is the same mount
 * (Phase 18.6): whether a path is a file or a directory, and the source the loader reads (an ES module, or the ES face
 * of a CommonJS module). Every process loads its ROM modules again, and asking the file system and reading each file
 * cost more than evaluating the module. The ROM is read-only, so an entry stays right while its mount lives; a new
 * mount (a computer booting a ROM directory in development) starts empty. Paths are computer paths, normalized
 * ({@code ..} resolved); each is cached under the ROM mount serving it ({@link FileSystem#romMounts}: several may lie
 * inside {@code /rom}). A path differing only in case misses the cache.
 */
public final class RomCache {
    private static final Map<Mount, Map<String, Optional<Object>>> CACHES = Collections.synchronizedMap(new WeakHashMap<>());

    private RomCache() {
    }

    /** The cached value {@code what} of the ROM file {@code path} ({@code compute} once), or {@code compute} off the ROM. */
    @SuppressWarnings("unchecked")
    public static <T> @Nullable T get(@Nullable FileSystem fileSystem, String path, String what, Supplier<@Nullable T> compute) {
        var mount = romMount(fileSystem, path);
        if (mount == null) return compute.get();
        var cache = CACHES.computeIfAbsent(mount, m -> new ConcurrentHashMap<>());
        var key = what + '\0' + path;
        var cached = cache.get(key);
        if (cached != null) return (T) cached.orElse(null);
        var value = compute.get();
        cache.put(key, Optional.ofNullable(value));
        return value;
    }

    /** Whether the computer path {@code path} lies on the ROM. */
    public static boolean isRom(@Nullable FileSystem fileSystem, String path) {
        return romMount(fileSystem, path) != null;
    }

    /** The ROM mount serving {@code path}: the one at the longest location containing it. */
    private static @Nullable Mount romMount(@Nullable FileSystem fileSystem, String path) {
        if (fileSystem == null) return null;
        var name = path.startsWith("/") ? path.substring(1) : path;
        Mount found = null;
        var length = -1;
        for (var entry : fileSystem.romMounts().entrySet()) {
            var location = entry.getKey();
            var contains = name.equals(location) || (name.startsWith(location) && name.length() > location.length()
                && name.charAt(location.length()) == '/');
            if (contains && location.length() > length) {
                found = entry.getValue();
                length = location.length();
            }
        }
        return found;
    }
}
