// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.filesystem.Mount;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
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
 * mount (a computer booting a ROM directory in development) starts empty. Paths are computer paths; nothing but the ROM
 * may be mounted inside {@code /rom} ({@link FileSystem#mountRom}), so a ROM path is one below {@code rom/}. Paths with
 * {@code ..} must be normalized first.
 */
final class RomCache {
    private static final Map<Mount, Map<String, Optional<Object>>> CACHES = Collections.synchronizedMap(new WeakHashMap<>());

    private RomCache() {
    }

    /** The cached value {@code what} of the ROM file {@code path} ({@code compute} once), or {@code compute} off the ROM. */
    @SuppressWarnings("unchecked")
    static <T> @Nullable T get(@Nullable FileSystem fileSystem, String path, String what, Supplier<@Nullable T> compute) {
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
    static boolean isRom(@Nullable FileSystem fileSystem, String path) {
        return romMount(fileSystem, path) != null;
    }

    /** The ROM mount of each file system (no other mount may lie inside /rom, so a path's prefix tells). */
    private static final Map<FileSystem, Optional<Mount>> ROMS = Collections.synchronizedMap(new WeakHashMap<>());

    private static @Nullable Mount romMount(@Nullable FileSystem fileSystem, String path) {
        if (fileSystem == null) return null;
        var name = path.startsWith("/") ? path.substring(1) : path;
        if (!name.equals("rom") && !name.startsWith("rom/")) return null;
        return ROMS.computeIfAbsent(fileSystem, RomCache::romOf).orElse(null);
    }

    private static Optional<Mount> romOf(FileSystem fileSystem) {
        try {
            return Optional.ofNullable(fileSystem.romMount("rom"));
        } catch (FileSystemException e) {
            return Optional.empty();
        }
    }
}
