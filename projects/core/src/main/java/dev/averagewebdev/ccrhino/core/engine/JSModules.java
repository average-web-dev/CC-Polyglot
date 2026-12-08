// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.function.Predicate;

/**
 * The rules of the JavaScript module loaders that do not depend on the engine: the ROM core modules and the hardware
 * modules. Rhino's {@link JSRequire} and the GraalJS binding's loader both use them, so the two engines resolve the
 * same ids the same way. The native modules ({@code internal/<name>}) are every module's to require (Phase 18.3
 * dropped the rule of #78); native functions check the calling process's rights instead.
 */
public final class JSModules {
    /**
     * Node-style core modules implemented in the ROM (TypeScript under {@code /rom/lib}). Like Node's core modules they
     * resolve before {@code require.paths}, so they cannot be shadowed and work whatever it says; they can also be
     * required with a {@code node:} prefix ({@code require('node:util')}). Every native module is
     * {@code internal/<name>}; the public module of that name is one of these, a ROM wrapper around it (#62).
     */
    public static final Set<String> ROM_CORE_MODULES = Set.of(
        "console", "process", "util", "readline", "readline/promises", "timers", "timers/promises", "tty", "term",
        "dgram", "dns", "dns/promises", "rednet", "rednet/promises", "gps", "gps/promises",
        "child_process", "config", "os", "events", "path", "geometry", "color", "image",
        "system", "system/promises", "peripheral", "peripheral/promises", "fs", "fs/promises",
        "redstone", "redstone/promises", "rs", "rs/promises", "screen", "screen/promises",
        "parallel", "parallel/promises", "async", "service", "service/promises",
        "turtle", "turtle/promises", "pocket", "pocket/promises", "commands", "commands/promises",
        "audio", "audio/promises", "audio/dfpwm"
    );

    /**
     * ROM core modules around the native module of a piece of hardware: they only exist when it does
     * ({@code require('turtle')} fails on a computer that is no turtle).
     */
    private static final Set<String> HARDWARE_MODULES = Set.of("turtle", "pocket", "commands");

    public static final String NODE_PREFIX = "node:";
    public static final String INTERNAL_PREFIX = "internal/";
    public static final String PROMISES_SUFFIX = "/promises";

    private JSModules() {
    }

    /** The absolute path of a ROM core module, or {@code null} if {@code id} does not name one. */
    public static @Nullable String romCoreModule(String id) {
        var name = id.startsWith(NODE_PREFIX) ? id.substring(NODE_PREFIX.length()) : id;
        return ROM_CORE_MODULES.contains(name) ? "/rom/lib/" + name : null;
    }

    /**
     * Whether {@code id} names a hardware module whose native module this computer does not have.
     *
     * @param hasNative Whether a native module of that id exists.
     */
    public static boolean missingHardware(String id, Predicate<String> hasNative) {
        var name = id.startsWith(NODE_PREFIX) ? id.substring(NODE_PREFIX.length()) : id;
        if (name.endsWith(PROMISES_SUFFIX)) name = name.substring(0, name.length() - PROMISES_SUFFIX.length());
        return HARDWARE_MODULES.contains(name) && !hasNative.test(INTERNAL_PREFIX + name);
    }

    /** A module path with a {@code .js} extension, unless its name has an extension already. */
    public static String addJsExtension(String path) {
        return FileSystem.getName(path).contains(".") ? path : path + ".js";
    }

    /** The file system's form of a path: no leading slash, no {@code .} / {@code ..} segments. */
    public static String normalize(String path) {
        return FileSystem.sanitizePath(path, false);
    }
}
