// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemWrapper;
import org.jspecify.annotations.Nullable;
import org.mozilla.javascript.*;

import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Module-loader infrastructure for the JS machine, exposed as {@code __cc_loader__} on the global scope.
 *
 * <p>Module sources are compiled here into an (interpreted) wrapper function named after the module's path, so errors
 * and stack traces carry the real file name and line. The actual module execution is intentionally handled by the
 * JS-side {@code require()} function (defined in {@link JSMachine#REQUIRE_SETUP_JS}): calling the wrapper from JS
 * preserves Rhino's interpreter frame chain, which is required for {@link Context#captureContinuation()} to work
 * through {@code require()}'d module code.
 *
 * <p>The native modules named {@code internal/<name>} are for ROM library code only (#78): a module may require them
 * when it lives in {@code /rom/lib} on the ROM mount ({@link #isRomLibrary(String)}). The caller is known by the
 * directory its {@code require} function was made for (a closure of the require setup, which programs cannot reach);
 * the global {@code require} of the bios, also reachable from programs through {@code globalThis} and {@code eval},
 * belongs to no module. For everybody else these modules do not exist: the id resolves as a file on
 * {@code require.paths} like any other bare name, and fails with {@code MODULE_NOT_FOUND}, as Node's own
 * {@code internal/*} modules do. Other code cannot run a ROM library module afresh either ({@code require.uncached}
 * serves it from the cache), so that it cannot replay the module's requires in a realm it has prepared.
 *
 * <p>This keeps programs off the native modules; it is no wall against a hostile program. Programs and the ROM share
 * one realm whose built-ins are mutable, so a program that patches, say, {@code Function.prototype.apply} sees the
 * objects ROM code passes through it. Native module objects have a null prototype (a getter on
 * {@code Object.prototype} sees none of them), and the helper modules compiled ROM code calls on every load
 * ({@code babel-helpers}, {@code tslib}, {@code internal/async}) are frozen, which closes the cheapest ways.
 */
@SuppressWarnings("serial")
final class JSRequire extends ScriptableObject {

    private final @Nullable FileSystem fileSystem;
    private final boolean restrictInternal;
    // Object.freeze as it was before any script ran: scripts may replace the global one.
    private final Callable freeze;
    private final Map<String, Object> nativeModules = new HashMap<>();
    // Resolved path -> module object ({ exports, id, filename }). The JS side calls setCache() *before* a module
    // executes, so circular requires find the partially-initialised module, and deleteCache() if it throws.
    private final Map<String, Scriptable> cache = new HashMap<>();

    /**
     * @param restrictInternal Whether only ROM library code may require {@code internal/*}. Off only for engine tests
     *                         without a ROM, whose scripts talk to the native modules directly.
     */
    JSRequire(Scriptable scope, @Nullable FileSystem fileSystem, boolean restrictInternal) {
        this.fileSystem = fileSystem;
        this.restrictInternal = restrictInternal;
        freeze = (Callable) ScriptableObject.getProperty((Scriptable) ScriptableObject.getProperty(scope, "Object"), "freeze");
        setParentScope(scope);
        setPrototype(ScriptableObject.getClassPrototype(scope, "Object"));
        ScriptableObject.putProperty(this, "lookup", new LookupFn());
        ScriptableObject.putProperty(this, "resolve", new ResolveFn());
        ScriptableObject.putProperty(this, "setCache", new SetCacheFn());
        ScriptableObject.putProperty(this, "deleteCache", new DeleteCacheFn());
    }

    /**
     * Register a native module. A plain object loses its prototype: ROM code reads members of native modules (Babel's
     * {@code interopRequireDefault} reads {@code __esModule}), and a getter a program put on {@code Object.prototype}
     * must not see them.
     */
    void registerNative(String id, Object exports) {
        nativeModules.put(id, withoutPrototype(exports));
    }

    /** Register a native module that cannot be changed either: a helper module programs share with the ROM. */
    void registerFrozenNative(Context cx, String id, Object exports) {
        nativeModules.put(id, freeze(cx, withoutPrototype(exports)));
    }

    /** A native module whose exports are created on its first {@code require}. */
    @FunctionalInterface
    interface LazyModule {
        Object create(Context cx, Scriptable scope);
    }

    /** Register a native module that is created on its first {@code require}, and frozen as by {@link #registerFrozenNative}. */
    void registerLazyNative(String id, LazyModule factory) {
        nativeModules.put(id, factory);
    }

    private static Object withoutPrototype(Object exports) {
        if (exports instanceof ScriptableObject object && !(exports instanceof Function)) object.setPrototype(null);
        return exports;
    }

    private Object freeze(Context cx, Object exports) {
        var scope = getParentScope();
        freeze.call(cx, scope, scope, new Object[]{ exports });
        return exports;
    }

    @Override
    public String getClassName() {
        return "JSRequire";
    }

    // --- path helpers -------------------------------------------------------

    /**
     * Node-style core modules implemented in the ROM (TypeScript under {@code /rom/lib}). Like Node's core modules they
     * resolve before {@code require.paths}, so they cannot be shadowed and work whatever it says; they can also
     * be required with a {@code node:} prefix ({@code require('node:util')}). Every native module is
     * {@code internal/<name>}; the public module of that name is one of these, a ROM wrapper around it (#62).
     */
    static final Set<String> ROM_CORE_MODULES = Set.of(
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

    private static final String NODE_PREFIX = "node:";
    static final String INTERNAL_PREFIX = "internal/";
    private static final String PROMISES_SUFFIX = "/promises";

    /** The absolute path of a ROM core module, or {@code null} if {@code id} does not name one. */
    static @Nullable String romCoreModule(String id) {
        var name = id.startsWith(NODE_PREFIX) ? id.substring(NODE_PREFIX.length()) : id;
        return ROM_CORE_MODULES.contains(name) ? "/rom/lib/" + name : null;
    }

    /** Whether {@code id} names a hardware module whose native module this computer does not have. */
    private boolean missingHardware(String id) {
        var name = id.startsWith(NODE_PREFIX) ? id.substring(NODE_PREFIX.length()) : id;
        if (name.endsWith(PROMISES_SUFFIX)) name = name.substring(0, name.length() - PROMISES_SUFFIX.length());
        return HARDWARE_MODULES.contains(name) && !nativeModules.containsKey(INTERNAL_PREFIX + name);
    }

    private static final String ROM_LIB = "rom/lib";

    /**
     * Whether {@code dir} is {@code /rom/lib} or below it, where the ROM's libraries are. Not the OS ({@code /rom/os})
     * or the programs ({@code /rom/bin}, {@code /rom/os/bin}, …): they use the public modules. Only the path: whether
     * the directory is on the ROM mount is {@link #isRomLibraryCode(String)}'s question.
     */
    static boolean isRomLibrary(String dir) {
        // Mounts are matched case-insensitively, so /ROM/LIB is the ROM too.
        var path = normalize(dir).toLowerCase(Locale.ROOT);
        return path.equals(ROM_LIB) || path.startsWith(ROM_LIB + "/");
    }

    /**
     * Whether a module in {@code dir} is ROM library code: in {@code /rom/lib}, and there on the read-only ROM mount
     * itself ({@link FileSystem#isRom(String)}), not on something mounted below it. {@link FileSystem#mount} refuses
     * such mounts anyway.
     */
    private boolean isRomLibraryCode(String dir) {
        if (fileSystem == null || !isRomLibrary(dir)) return false;
        try {
            return fileSystem.isRom(normalize(dir));
        } catch (FileSystemException e) {
            return false;
        }
    }

    /** Whether {@code id} names a native module that a module in {@code dir} must not see. */
    private boolean hidden(String id, String dir) {
        return restrictInternal && id.startsWith(INTERNAL_PREFIX) && !isRomLibraryCode(dir);
    }

    /**
     * Whether a module in {@code dir} may run the module at {@code resolved} afresh ({@code require.uncached}). Not a
     * ROM library module from elsewhere: it would require the native modules again, in a realm its caller may have
     * prepared (a patched helper, a getter on a prototype). Such a caller gets the cached module.
     */
    private boolean mayRunAgain(String resolved, String dir) {
        return !restrictInternal || !isRomLibraryCode(FileSystem.getDirectory(resolved)) || isRomLibraryCode(dir);
    }

    private String resolvePath(String id, String currentDir, @Nullable Object jsPaths) {
        var core = romCoreModule(id);
        if (core != null) return addJsExtension(normalize(core));

        if (id.startsWith("./") || id.startsWith("../")) {
            var base = currentDir.isEmpty() ? id : currentDir + "/" + id;
            return addJsExtension(normalize(base));
        }
        if (id.startsWith("/")) {
            return addJsExtension(normalize(id));
        }
        // Bare name: iterate require.paths forwarded from the JS side.
        if (jsPaths instanceof NativeArray arr) {
            var len = (int) arr.getLength();
            for (var i = 0; i < len; i++) {
                var dir = Context.toString(arr.get(i, arr));
                var candidate = addJsExtension(normalize(dir + "/" + id));
                if (existsQuietly(candidate)) return candidate;
            }
        }
        // Fallback: /rom/apis when paths is not yet set (e.g. during bios bootstrap).
        var candidate = addJsExtension(normalize("/rom/apis/" + id));
        if (existsQuietly(candidate)) return candidate;
        return addJsExtension(normalize(id));
    }

    private static String addJsExtension(String path) {
        return FileSystem.getName(path).contains(".") ? path : path + ".js";
    }

    private static String normalize(String path) {
        return FileSystem.sanitizePath(path, false);
    }

    private boolean existsQuietly(String path) {
        if (fileSystem == null) return false;
        try {
            return fileSystem.exists(path);
        } catch (FileSystemException ignored) {
            return false;
        }
    }

    /** A JS {@code Error} whose message is exactly {@code MODULE_NOT_FOUND: id} (no appended source position). */
    private static RuntimeException moduleNotFound(String id) {
        return ScriptRuntime.constructError("Error", "MODULE_NOT_FOUND: " + id);
    }

    private String loadSource(String id, String resolved) {
        if (fileSystem == null) throw moduleNotFound(id);
        try {
            if (!fileSystem.exists(resolved)) throw moduleNotFound(id);
            try (FileSystemWrapper<SeekableByteChannel> wrapper = fileSystem.openForRead(resolved)) {
                return new String(Channels.newInputStream(wrapper.get()).readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (FileSystemException | IOException e) {
            throw moduleNotFound(id);
        }
    }

    /**
     * Wrap a module's source in a {@code function (module, exports, require, __filename, __dirname)}. The header is
     * on the same line as the first source line, so line numbers in errors match the file.
     */
    private Function compileModule(Context cx, String source, String resolved) {
        var wrapped = "function (module, exports, require, __filename, __dirname) {" + source + "\n}";
        return cx.compileFunction(ScriptableObject.getTopLevelScope(this), wrapped, "/" + resolved, 1, null);
    }

    // --- JS-callable methods ------------------------------------------------

    private static @Nullable Object jsPaths(Object[] args) {
        return args.length > 2 ? args[2] : null;
    }

    private static String currentDir(Object[] args) {
        return args.length > 1 && !(args[1] instanceof Undefined) ? Context.toString(args[1]) : "";
    }

    /**
     * {@code loader.lookup(id, currentDir, paths, uncached)} — resolves a module without executing it.
     *
     * Returns:
     * <ul>
     *   <li>The exports object directly if the module is native, or cached and {@code uncached} is false.</li>
     *   <li>A load-spec object {@code {__CC_LOAD__:true, cache, resolved, fn, dir}} if the module
     *       source was found on the filesystem and needs to be executed by the JS side ({@code cache}: whether to
     *       cache it; false for an {@code uncached} lookup the caller may make).</li>
     * </ul>
     * Throws a JS error if the module cannot be found.
     */
    private final class LookupFn extends BaseFunction {
        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            var id = Context.toString(args[0]);

            var nat = hidden(id, currentDir(args)) ? null : nativeModules.get(id);
            if (nat instanceof LazyModule lazy) {
                nat = freeze(cx, withoutPrototype(lazy.create(cx, ScriptableObject.getTopLevelScope(JSRequire.this))));
                nativeModules.put(id, nat);
            }
            if (nat != null) return nat;
            if (missingHardware(id)) throw moduleNotFound(id);

            var resolved = resolvePath(id, currentDir(args), jsPaths(args));

            var uncached = args.length > 3 && Context.toBoolean(args[3]) && mayRunAgain(resolved, currentDir(args));
            if (!uncached) {
                var cached = cache.get(resolved);
                if (cached != null) return ScriptableObject.getProperty(cached, "exports");
            }

            var source = loadSource(id, resolved);
            var dir = FileSystem.getDirectory(resolved);

            var spec = cx.newObject(scope);
            ScriptableObject.putProperty(spec, "__CC_LOAD__", Boolean.TRUE);
            ScriptableObject.putProperty(spec, "cache", !uncached);
            ScriptableObject.putProperty(spec, "resolved", resolved);
            ScriptableObject.putProperty(spec, "fn", compileModule(cx, source, resolved));
            ScriptableObject.putProperty(spec, "dir", dir.isEmpty() ? "/" : dir);
            return spec;
        }
    }

    /**
     * {@code loader.resolve(id, currentDir, paths)} — returns the absolute path a module id resolves to (or the id
     * itself for native modules) without executing it. Throws {@code MODULE_NOT_FOUND} if there is no such module.
     */
    private final class ResolveFn extends BaseFunction {
        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            var id = Context.toString(args[0]);
            if (nativeModules.containsKey(id) && !hidden(id, currentDir(args))) return id;
            if (missingHardware(id)) throw moduleNotFound(id);

            var resolved = resolvePath(id, currentDir(args), jsPaths(args));
            if (!cache.containsKey(resolved) && !existsQuietly(resolved)) {
                throw moduleNotFound(id);
            }
            return resolved;
        }
    }

    /** {@code loader.setCache(resolved, module)} — caches a module object before its body executes. */
    private final class SetCacheFn extends BaseFunction {
        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            if (!(args[1] instanceof Scriptable module)) throw Context.reportRuntimeError("module must be an object");
            cache.put(Context.toString(args[0]), module);
            return Undefined.instance;
        }
    }

    /** {@code loader.deleteCache(resolved)} — evicts a module whose body threw. */
    private final class DeleteCacheFn extends BaseFunction {
        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            cache.remove(Context.toString(args[0]));
            return Undefined.instance;
        }
    }
}
