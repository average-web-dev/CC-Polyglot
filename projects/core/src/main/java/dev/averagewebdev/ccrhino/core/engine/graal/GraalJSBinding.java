// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.Events;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.CoreConfig;
import dev.averagewebdev.ccrhino.core.apis.events.CoreEvents;
import dev.averagewebdev.ccrhino.core.apis.events.RedstoneEvent;
import dev.averagewebdev.ccrhino.core.engine.JSModules;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * The JavaScript binding of a process: its GraalJS context, {@code runtime.js} (the globals and the loop's entry
 * points), the host functions {@code runtime.js} calls, the module loaders, and the host bridge ({@link GraalBridge},
 * {@link GraalValues}). Everything language-neutral (the thread, the loop, parking, the permit, signals, timers) is the
 * host's, {@link GraalProcess}; this class only translates.
 * <p>
 * Modules (Phase 18.3, decided by the user on 2026-12-08: native ES modules): {@code import} is GraalJS's own ES module
 * loader, reading through the process's {@link ModuleFileSystem} (the computer's mounts, read-only), which resolves
 * bare specifiers and hands out ES module faces for native modules and CommonJS files ({@link ModuleFormat}).
 * {@code require} is the CommonJS loader of {@code runtime.js}; it loads an ES module through {@link #importSync}.
 */
final class GraalJSBinding implements GuestRuntime {
    private static final Logger LOG = LoggerFactory.getLogger(GraalJSBinding.class);

    private static final String RUNTIME_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/graal/runtime.js";
    private static final String BABEL_HELPERS_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/babel-helpers.js";

    static {
        // The core runtime's events (JSEventEmitter registers them on Rhino, a class GraalJS never loads).
        Events.register(CoreEvents.class, RedstoneEvent.class);
    }

    private static volatile @Nullable Source runtimeSource;
    private static volatile @Nullable Source babelHelpersSource;

    /** Where the ES module faces of the native modules live ({@code /@native/internal/fs.js}). */
    private static final String NATIVE_DIR = "@native/";
    /** Where the faces of ROM modules imported by name live ({@code /@builtin/rom/lib/fs.js}, Phase 18.4). */
    private static final String BUILTIN_DIR = "@builtin/";

    private final GraalProcess process;
    private final GraalJSMachine machine;
    private final ModuleFileSystem modules;
    /** The faces of ROM ES modules imported by name, and which ROM files are ES modules ({@code null}: CommonJS). */
    private final Map<String, Optional<String>> builtinFaces = new HashMap<>();
    private int freshImports;
    /** The errors {@link #importSync} threw, which GraalJS throws once more from a promise job. */
    private final List<Value> requireErrors = new ArrayList<>();
    private volatile @Nullable Context context;
    private @Nullable GraalBridge bridge;
    private @Nullable Value babelHelpers;

    GraalJSBinding(GraalProcess process) {
        this.process = process;
        machine = process.machine;
        modules = new ModuleFileSystem(machine.fileSystem(), new ModuleFileSystem.Resolver() {
            @Override
            public @Nullable String bare(String specifier) {
                return resolveBare(specifier);
            }

            @Override
            public @Nullable String generated(String path) {
                var face = nativeFace(path);
                return face != null ? face : builtinFace(path);
            }

            @Override
            public byte[] source(String path, byte[] bytes) {
                return esmSource(path, bytes);
            }
        });
    }

    /** The host bridge, once the context exists. */
    @Nullable GraalBridge bridge() {
        return bridge;
    }

    private GraalBridge requireBridge() {
        return Objects.requireNonNull(bridge);
    }

    // ── GuestRuntime ────────────────────────────────────────────────────────────────

    @Override
    public void create() {
        var context = this.context = GraalEngine.newContext(new GraalEngine.LogStream("process " + process.pid), modules);
        var runtime = context.eval(runtimeSource()).execute(host());
        bridge = new GraalBridge(process, runtime);
    }

    @Override
    public void runMain(@Nullable String program) {
        if (program == null) {
            Objects.requireNonNull(context).eval(Source.newBuilder("js", machine.bios(), "bios.js").buildLiteral());
        } else {
            requireBridge().runtime.invokeMember("main", program);
        }
    }

    @Override
    public void dispatchEvent(String name, List<@Nullable Object> arguments) {
        var bridge = requireBridge();
        bridge.runtime.invokeMember("event", name, bridge.values.toJs(arguments, false));
    }

    @Override
    public void runTimer(int id) {
        requireBridge().runtime.invokeMember("timer", id);
    }

    @Override
    public void runImmediate(int id) {
        requireBridge().runtime.invokeMember("immediate", id);
    }

    @Override
    public void signal(Signal signal) {
        requireBridge().runtime.invokeMember("signal", signal.name(), signal.number());
    }

    @Override
    public void settle(GraalJSMachine.Operation operation) {
        var bridge = requireBridge();
        var error = operation.error;
        var value = error != null ? bridge.errorValue(NativeError.of(error)) : bridge.values.toJsResult(operation.values, true);
        bridge.runtime.invokeMember("settle", operation.id, error == null, value);
    }

    @Override
    public int runExitListeners(int code) {
        return requireBridge().runtime.invokeMember("exit", code).asInt();
    }

    @Override
    public Failure classify(RuntimeException e) {
        if (e instanceof PolyglotException polyglot) {
            if (polyglot.isCancelled()) return new Failure(FailureKind.CANCELLED, null);
            if (polyglot.isHostException() && polyglot.asHostException() instanceof GraalProcess.Ended) {
                return new Failure(FailureKind.CANCELLED, null);
            }
            if (polyglot.isInterrupted()) return new Failure(FailureKind.INTERRUPTED, null);
            if (polyglot.isResourceExhausted()) return new Failure(FailureKind.EXHAUSTED, null);
            if (polyglot.isGuestException()) {
                var guest = polyglot.getGuestObject();
                if (guest != null && requireErrors.remove(guest)) return new Failure(FailureKind.HANDLED, null);
                return new Failure(FailureKind.GUEST, describe(polyglot));
            }
        }
        // A context cancelled (closed) while a host call ran a guest callback: the cancellation reaches this thread
        // wrapped in the host call's exception.
        if (cancelled(e)) return new Failure(FailureKind.CANCELLED, null);
        LOG.error("Unexpected exception in GraalJS process {}", process.pid, e);
        return new Failure(FailureKind.INTERNAL, null);
    }

    private static boolean cancelled(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof PolyglotException polyglot && polyglot.isCancelled()) return true;
            if ("Context execution was cancelled.".equals(cause.getMessage())) return true;
            if (cause.getCause() == cause) break;
        }
        return false;
    }

    @Override
    public void interrupt(Duration wait) throws TimeoutException {
        var context = this.context;
        if (context != null) context.interrupt(wait);
    }

    @Override
    public void cancelFromInside() {
        Objects.requireNonNull(context).close(true);
    }

    @Override
    public void close() {
        var context = this.context;
        if (context == null) return;
        try {
            context.close(true);
        } catch (RuntimeException e) {
            LOG.debug("Closing the context of GraalJS process {}", process.pid, e);
        }
    }

    private String describe(PolyglotException e) {
        var guest = e.getGuestObject();
        var bridge = this.bridge;
        if (guest != null && bridge != null) {
            try {
                return bridge.runtime.invokeMember("describe", guest).asString();
            } catch (PolyglotException ignored) {
                // The context is unusable (an interrupt, a cancel): fall back to GraalJS's message.
            }
        }
        return Objects.requireNonNullElse(e.getMessage(), "Error");
    }

    private String describe(Value error) {
        return requireBridge().runtime.invokeMember("describe", error).asString();
    }

    // ── Modules ─────────────────────────────────────────────────────────────────────

    /** The modules runtime.js implements itself. */
    private static final Set<String> ENGINE_MODULES = Set.of(
        "internal/events", "internal/events/promises", "internal/loop", "internal/process",
        // Rhino's green threads and nested loops: stand-ins that say they are not available (Phase 18.5).
        "internal/parallel", "internal/parallel/promises", "internal/async"
    );

    private boolean isNative(String id) {
        return machine.isNativeModule(id) || ENGINE_MODULES.contains(id);
    }

    /**
     * {@code require}: resolve {@code id} for a module in {@code dir}: {@code {native}} for a native module, otherwise
     * {@code {path, dir}}. Every module may require the native ones (Phase 18.3 dropped #78).
     */
    private Value resolve(String id, String dir, Value paths) {
        var bridge = requireBridge();
        var result = new HashMap<String, Object>();
        if (isNative(id)) {
            result.put("native", id);
            return bridge.values.toJs(result, false);
        }
        if (JSModules.missingHardware(id, machine::isNativeModule)) throw moduleNotFound(id);
        var resolved = resolveFile(id, dir, () -> strings(paths), true);
        if (resolved == null) throw moduleNotFound(id);
        var file = resolved.computerPath();
        result.put("path", "/" + file);
        result.put("dir", "/" + FileSystem.getDirectory(file));
        return bridge.values.toJs(result, false);
    }

    /**
     * The module file {@code id} names for a module in {@code dir}: a ROM core module, a path relative to {@code dir}
     * or absolute, or a name on {@code paths} ({@code require.paths}); with {@code rootFallback} (CommonJS, as on
     * Rhino) a bare name nowhere on them is looked up at the root.
     */
    private @Nullable ModulePath resolveFile(String id, String dir, Supplier<List<String>> paths, boolean rootFallback) {
        var core = JSModules.romCoreModule(id);
        if (core != null) return locate(core);
        if (id.equals(".") || id.equals("..") || id.startsWith("./") || id.startsWith("../")) return locate("/" + dir + "/" + id);
        if (id.startsWith("/")) return locate(id);
        // Asking the guest for require.paths costs a call into it: only for a name that is no ROM core module or path.
        for (var path : paths.get()) {
            var found = locate(path + "/" + id);
            if (found != null) return found;
        }
        return rootFallback ? locate("/" + id) : null;
    }

    private @Nullable ModulePath locate(String path) {
        try {
            return modules.locate((ModulePath) ModulePath.of(path).normalize());
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * {@code import}: the absolute path of a bare specifier, or {@code null} (see {@link ModuleFileSystem.Resolver#bare}).
     * A ROM ES module imported by name is reached through its {@linkplain #builtinFace face}, as Node's built-in modules
     * are: {@code import fs from 'fs'} is the module itself.
     */
    private @Nullable String resolveBare(String specifier) {
        if (isNative(specifier)) return "/" + NATIVE_DIR + specifier + ".js";
        if (JSModules.missingHardware(specifier, machine::isNativeModule)) return null;
        var resolved = resolveFile(specifier, "", this::modulePaths, false);
        if (resolved == null) return null;
        var file = resolved.computerPath();
        if (resolved.query().isEmpty() && romEsmFace(file) != null) return "/" + BUILTIN_DIR + file;
        return resolved.toString();
    }

    /** The face at {@code path} ({@code @builtin/rom/lib/fs.js}) of a ROM ES module imported by name, or {@code null}. */
    private @Nullable String builtinFace(String path) {
        return path.startsWith(BUILTIN_DIR) ? romEsmFace(path.substring(BUILTIN_DIR.length())) : null;
    }

    /**
     * The face of the ROM file {@code file} when imported by name, or {@code null} if it is no ROM ES module. ROM modules
     * have named exports only (#49), and on Rhino a default import of one is the module object: the face keeps that
     * meaning (Phase 18.4). Its default export is the module's namespace (the object {@code require} gives too), or its
     * {@code "module.exports"} export (a module whose value is one object, such as {@code console}); its other exports
     * are the module's.
     */
    private @Nullable String romEsmFace(String file) {
        if (!file.endsWith(".js")) return null;
        return builtinFaces.computeIfAbsent(file, f -> {
            if (!isRom(f)) return Optional.empty();
            // Finding the "module.exports" export searches the source: once for every process (Phase 18.6c).
            return Objects.requireNonNull(RomCache.get(machine.fileSystem(), f, "builtin face", () -> {
                String text;
                try {
                    text = readText(f);
                } catch (RuntimeException e) {
                    return Optional.<String>empty();
                }
                if (kindOf(f, text) != ModuleFormat.Kind.ESM) return Optional.<String>empty();
                return Optional.of(ModuleFormat.builtinFace("/" + f, ModuleFormat.exportsModuleValue(text)));
            }));
        }).orElse(null);
    }

    /** {@code require.paths} as it is now. */
    private List<String> modulePaths() {
        var bridge = this.bridge;
        return bridge == null ? List.of("/rom/lib") : strings(bridge.runtime.getMember("paths").execute());
    }

    private static List<String> strings(Value array) {
        if (!array.hasArrayElements()) return List.of();
        var out = new ArrayList<String>();
        for (long i = 0; i < array.getArraySize(); i++) {
            var element = array.getArrayElement(i);
            out.add(element.isString() ? element.asString() : element.toString());
        }
        return out;
    }

    /** The ES module face of the native module at {@code path} ({@code @native/internal/fs.js}), or {@code null}. */
    private @Nullable String nativeFace(String path) {
        if (!path.startsWith(NATIVE_DIR) || !path.endsWith(".js")) return null;
        var id = path.substring(NATIVE_DIR.length(), path.length() - ".js".length());
        if (!isNative(id)) return null;
        var face = machine.nativeFaces.get(id);
        if (face != null) return face;
        // Not computeIfAbsent: this runs guest code, which may load other modules meanwhile.
        // The engine's own modules live in runtime.js; the face needs their members too.
        var module = ENGINE_MODULES.contains(id) ? requireBridge().runtime.invokeMember("nativeModule", id) : nativeModule(id);
        face = ModuleFormat.nativeFace(id, module.getMemberKeys());
        var known = machine.nativeFaces.putIfAbsent(id, face);
        return known != null ? known : face;
    }

    /** What the ES module loader reads from a file: an ES module as it is, a CommonJS module as its face. */
    private byte[] esmSource(String path, byte[] bytes) {
        if (path.endsWith(".json")) return bytes;
        var text = new String(bytes, StandardCharsets.UTF_8);
        if (kindOf(path, text) == ModuleFormat.Kind.ESM) return bytes;
        return (byte[]) fileFact("face", path, text,
            () -> ModuleFormat.commonJsFace("/" + path, ModuleFormat.exportNames(text)).getBytes(StandardCharsets.UTF_8));
    }

    /** {@code require}: whether the file at {@code path} is an ES module. */
    private boolean isEsm(String path) {
        var normalized = JSModules.normalize(path);
        return kindOf(normalized, readText(normalized)) == ModuleFormat.Kind.ESM;
    }

    /**
     * Whether the file at {@code path} is an ES module or CommonJS: its extension, else its syntax. A source with
     * {@code import} / {@code export} declarations that does not compile as a CommonJS module is an ES module.
     */
    private ModuleFormat.Kind kindOf(String path, String text) {
        var kind = ModuleFormat.byExtension(path);
        if (kind != null) return kind;
        // Telling them apart parses the source as CommonJS, which GraalJS does not cache when it fails: about 0.5 ms
        // per module and process. A ROM file's kind is kept for every process (Phase 18.6).
        if (isRom(path)) return Objects.requireNonNull(RomCache.get(machine.fileSystem(), path, "format", () -> parseKind(path, text)));
        return (ModuleFormat.Kind) fileFact("kind", path, text, () -> parseKind(path, text));
    }

    /** A fact about the computer's file {@code path} with the content {@code text}, shared by the computer's processes. */
    private Object fileFact(String what, String path, String text, Supplier<Object> compute) {
        // The same file may be edited between two loads.
        var key = what + '\0' + path + '\0' + text.length() + '\0' + text.hashCode();
        var known = machine.fileFacts.get(key);
        if (known != null) return known;
        var value = compute.get();
        machine.fileFacts.put(key, value);
        return value;
    }

    private ModuleFormat.Kind parseKind(String path, String text) {
        if (!ModuleFormat.mayBeEsm(text)) return ModuleFormat.Kind.COMMONJS;
        try {
            Objects.requireNonNull(context).parse(ModuleSources.module("/" + path, text, isRom(path)));
            return ModuleFormat.Kind.COMMONJS;
        } catch (PolyglotException e) {
            if (!e.isSyntaxError()) throw e;
            return ModuleFormat.Kind.ESM;
        }
    }

    private boolean isRom(String path) {
        return RomCache.isRom(machine.fileSystem(), path);
    }

    private String readText(String path) {
        var fileSystem = machine.fileSystem();
        if (fileSystem == null) throw moduleNotFound(path);
        var text = RomCache.get(fileSystem, path, "text", () -> {
            try (var wrapper = fileSystem.openForRead(path)) {
                return new String(Channels.newInputStream(wrapper.get()).readAllBytes(), StandardCharsets.UTF_8);
            } catch (FileSystemException | IOException e) {
                return null;
            }
        });
        if (text == null) throw moduleNotFound("/" + path);
        return text;
    }

    private RuntimeException moduleNotFound(String id) {
        return requireBridge().error("Error", "MODULE_NOT_FOUND: " + id, Map.of("code", "MODULE_NOT_FOUND"));
    }

    /** A CommonJS module's function: {@code (module, exports, require, __filename, __dirname)}. */
    private Value compile(String path) {
        var normalized = JSModules.normalize(path);
        var text = readText(normalized);
        return Objects.requireNonNull(context).eval(ModuleSources.module(path, text, isRom(normalized)));
    }

    /**
     * {@code require} of an ES module: link and run it now (not in a later job), and return its namespace. With
     * {@code fresh}, another instance of it ({@code ?fresh=n}, as Node's queries): {@code require.uncached}.
     */
    private Value importSync(String path, boolean fresh) {
        var specifier = fresh ? path + ModulePath.QUERY + "fresh=" + ++freshImports : path;
        var source = Source.newBuilder("js", "import * as ns from " + ModuleFormat.quote(specifier) + ";\nexport { ns };\nns;\n", "require.mjs")
            .mimeType("application/javascript+module").buildLiteral();
        Value result;
        try {
            result = Objects.requireNonNull(context).eval(source);
        } catch (PolyglotException e) {
            // GraalJS throws the module's error again later, from the evaluation's rejected promise (a promise job):
            // the caller got it here, so that one ends nothing (classify).
            if (e.isGuestException() && e.getGuestObject() != null) requireErrors.add(e.getGuestObject());
            throw e;
        }
        // An evaluation that waits (top-level await in the module or what it imports) returns its promise.
        if (result.getMetaObject() != null) {
            throw requireBridge().error("Error", "require() cannot be used on an ES module graph with top-level await: " + path
                + ". Use import() instead.", Map.of("code", "ERR_REQUIRE_ASYNC_MODULE"));
        }
        return result;
    }

    private Value nativeModule(String name) {
        var bridge = requireBridge();
        if (GraalJSMachine.BABEL_HELPERS.equals(name)) {
            // One frozen object per process, as on Rhino (JSRequire), so programs cannot patch what the ROM uses.
            var helpers = babelHelpers;
            if (helpers == null) {
                helpers = bridge.runtime.getMember("freeze").execute(Objects.requireNonNull(context).eval(babelHelpersSource()));
                babelHelpers = helpers;
            }
            return helpers;
        }
        var module = bridge.module(name);
        if (module == null) throw moduleNotFound(name);
        return module;
    }

    private static Source runtimeSource() {
        var source = runtimeSource;
        if (source == null) runtimeSource = source = loadSource(RUNTIME_RESOURCE, "cc-rhino-runtime.js");
        return source;
    }

    private static Source babelHelpersSource() {
        var source = babelHelpersSource;
        if (source == null) babelHelpersSource = source = loadSource(BABEL_HELPERS_RESOURCE, GraalJSMachine.BABEL_HELPERS + ".js");
        return source;
    }

    static Source loadSource(String resource, String name) {
        return Source.newBuilder("js", loadText(resource), name).buildLiteral();
    }

    static String loadText(String resource) {
        try (var stream = GraalJSBinding.class.getResourceAsStream(resource)) {
            return new String(Objects.requireNonNull(stream, "Missing resource " + resource).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ── The host functions of runtime.js ────────────────────────────────────────────

    private ProxyObject host() {
        var host = new HashMap<String, Object>();
        // The limit GraalEngine.newContext just gave the context, for the BigInt conversions runtime.js guards.
        host.put("stringLengthLimit", CoreConfig.jsMaxStringLength);
        host.put("info", fn(args -> info()));
        host.put("listen", fn(args -> {
            process.listen(args[0].asString(), args[1].asBoolean());
            return null;
        }));
        host.put("isNativeEvent", fn(args -> Events.isNative(args[0].asString())));
        host.put("emitOthers", fn(args -> {
            // Copies only for another process: an emit within one process costs no conversion (Phase 18.6).
            if (!process.othersListen(args[0].asString())) return false;
            var values = requireBridge().values;
            var list = args[1];
            var converted = new Object[(int) list.getArraySize()];
            try {
                for (var i = 0; i < converted.length; i++) converted[i] = values.toJavaForClone(list.getArrayElement(i));
            } catch (ScriptException e) {
                throw requireBridge().scriptError(e);
            }
            return process.emitOthers(args[0].asString(), converted);
        }));
        host.put("immediate", fn(args -> process.addImmediate()));
        host.put("clearImmediate", fn(args -> {
            process.clearImmediate(args[0].asInt());
            return null;
        }));
        host.put("uncaught", fn(args -> {
            // Quiet: the ROM reported it on the program's stderr (internal/process hooks).
            var quiet = args.length > 1 && args[1].isBoolean() && args[1].asBoolean();
            process.reportFailure(() -> quiet ? "" : describe(args[0]));
            return null;
        }));
        host.put("unhandled", fn(args -> {
            process.reportFailure(() -> "Unhandled promise rejection: " + describe(args[0]));
            return null;
        }));
        host.put("timerStart", fn(args -> process.timerStart(args[0].asLong(), args[1].asBoolean(), args[2].asBoolean(), args[3].asInt())));
        host.put("timerCancel", fn(args -> process.timerCancel(args[0].asInt())));
        host.put("timerRefresh", fn(args -> process.timerRefresh(args[0].asInt())));
        host.put("timerRef", fn(args -> {
            process.timerRef(args[0].asInt(), args[1].asBoolean());
            return null;
        }));
        host.put("timerPending", fn(args -> process.timerPending(args[0].asInt())));
        host.put("handle", fn(args -> process.openHandle()));
        host.put("handleRef", fn(args -> {
            process.refHandle(args[0].asInt(), args[1].asBoolean());
            return null;
        }));
        host.put("handleClose", fn(args -> {
            process.closeHandle(args[0].asInt());
            return null;
        }));
        host.put("resolve", fn(args -> resolve(args[0].asString(), args[1].asString(), args[2])));
        host.put("compile", fn(args -> compile(args[0].asString())));
        host.put("isEsm", fn(args -> isEsm(args[0].asString())));
        host.put("importSync", fn(args -> importSync(args[0].asString(), args[1].asBoolean())));
        host.put("native", fn(args -> nativeModule(args[0].asString())));
        host.put("catchSignal", fn(args -> {
            process.catchSignal(args[0].asString(), args[1].asBoolean());
            return null;
        }));
        host.put("write", fn(args -> {
            process.write(args[0].asInt(), args[1].asString());
            return null;
        }));
        host.put("kill", fn(args -> {
            var signal = args[1].isNumber() ? Signal.ofNumber(args[1].asInt()) : Signal.ofName(args[1].asString());
            if (signal == null) {
                throw requireBridge().error("TypeError", "Unknown signal: " + args[1], Map.of("code", "ERR_UNKNOWN_SIGNAL"));
            }
            if (!process.kill(args[0].asInt(), signal)) throw requireBridge().error("Error", "kill ESRCH", Map.of("code", "ESRCH"));
            return true;
        }));
        host.put("exiting", fn(args -> {
            process.exiting();
            return null;
        }));
        host.put("exitNow", fn(args -> {
            process.exitNow(args[0].asInt());
            return null;
        }));
        return ProxyObject.fromMap(host);
    }

    private String info() {
        var json = new StringBuilder("{");
        json.append("\"pid\":").append(process.pid).append(",\"ppid\":").append(process.ppid);
        json.append(",\"cwd\":");
        Json.string(json, process.cwd());
        json.append(",\"argv\":[");
        var argv = process.argv();
        for (var i = 0; i < argv.size(); i++) {
            if (i > 0) json.append(',');
            Json.string(json, argv.get(i));
        }
        json.append("],\"env\":{");
        var first = true;
        for (var entry : process.environment().entrySet()) {
            if (!first) json.append(',');
            first = false;
            Json.string(json, entry.getKey());
            json.append(':');
            Json.string(json, entry.getValue());
        }
        return json.append("}}").toString();
    }

    @FunctionalInterface
    private interface HostFunction {
        @Nullable Object apply(Value[] arguments);
    }

    /** A host function of the runtime: failures go through {@link NativeError}, like those of native methods. */
    private ProxyExecutable fn(HostFunction function) {
        return arguments -> {
            var bridge = this.bridge;
            // Host functions count towards the nesting limit too (a getter or a proxy trap may call back in).
            if (bridge != null) bridge.enterHost();
            try {
                return function.apply(arguments);
            } catch (Throwable e) {
                if (bridge == null) throw NativeError.sneaky(e);
                throw bridge.guestError(e, "the GraalJS runtime of process " + process.pid);
            } finally {
                if (bridge != null) bridge.leaveHost();
            }
        };
    }

    /** Minimal JSON string encoding. */
    static final class Json {
        private Json() {
        }

        static void string(StringBuilder out, String value) {
            out.append('"');
            for (var i = 0; i < value.length(); i++) {
                var c = value.charAt(i);
                switch (c) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                    }
                }
            }
            out.append('"');
        }
    }
}
