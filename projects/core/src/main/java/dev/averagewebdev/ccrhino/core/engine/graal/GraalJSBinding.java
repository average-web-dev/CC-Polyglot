// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.Events;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * The JavaScript binding of a process: its GraalJS context, {@code runtime.js} (the globals and the loop's entry
 * points), the host functions {@code runtime.js} calls, the CommonJS loader, and the host bridge ({@link GraalBridge},
 * {@link GraalValues}). Everything language-neutral (the thread, the loop, parking, the permit, signals, timers) is the
 * host's, {@link GraalProcess}; this class only translates.
 */
final class GraalJSBinding implements GuestRuntime {
    private static final Logger LOG = LoggerFactory.getLogger(GraalJSBinding.class);

    private static final String RUNTIME_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/graal/runtime.js";
    private static final String BABEL_HELPERS_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/babel-helpers.js";

    private static volatile @Nullable Source runtimeSource;
    private static volatile @Nullable Source babelHelpersSource;

    private final GraalProcess process;
    private final GraalJSMachine machine;
    private volatile @Nullable Context context;
    private @Nullable GraalBridge bridge;
    private @Nullable Value babelHelpers;

    GraalJSBinding(GraalProcess process) {
        this.process = process;
        machine = process.machine;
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
        var context = this.context = GraalEngine.newContext(new GraalEngine.LogStream("process " + process.pid));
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
            if (polyglot.isGuestException()) return new Failure(FailureKind.GUEST, describe(polyglot));
        }
        LOG.error("Unexpected exception in GraalJS process {}", process.pid, e);
        return new Failure(FailureKind.INTERNAL, null);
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

    private Value resolve(String id, String dir, Value paths) {
        var bridge = requireBridge();
        var result = new HashMap<String, Object>();
        if (machine.isNativeModule(id)) {
            result.put("native", id);
            return bridge.values.toJs(result, false);
        }
        var resolved = resolvePath(id, dir, paths);
        if (!exists(resolved)) throw moduleNotFound(id);
        var directory = FileSystem.getDirectory(resolved);
        result.put("path", "/" + resolved);
        result.put("dir", "/" + directory);
        return bridge.values.toJs(result, false);
    }

    private String resolvePath(String id, String dir, Value paths) {
        var core = romCoreModule(id);
        if (core != null) return addJsExtension(normalize(core));
        if (id.startsWith("./") || id.startsWith("../")) return addJsExtension(normalize(dir.isEmpty() ? id : dir + "/" + id));
        if (id.startsWith("/")) return addJsExtension(normalize(id));
        for (long i = 0; i < paths.getArraySize(); i++) {
            var candidate = addJsExtension(normalize(paths.getArrayElement(i).asString() + "/" + id));
            if (exists(candidate)) return candidate;
        }
        return addJsExtension(normalize(id));
    }

    private static final Set<String> ROM_CORE_MODULES = Set.of(
        "console", "process", "util", "readline", "readline/promises", "timers", "timers/promises", "tty", "term",
        "dgram", "dns", "dns/promises", "rednet", "rednet/promises", "gps", "gps/promises",
        "child_process", "config", "os", "events", "path", "geometry", "color", "image",
        "system", "system/promises", "peripheral", "peripheral/promises", "fs", "fs/promises",
        "redstone", "redstone/promises", "rs", "rs/promises", "screen", "screen/promises",
        "parallel", "parallel/promises", "async", "service", "service/promises",
        "turtle", "turtle/promises", "pocket", "pocket/promises", "commands", "commands/promises",
        "audio", "audio/promises", "audio/dfpwm"
    );

    private static @Nullable String romCoreModule(String id) {
        var name = id.startsWith("node:") ? id.substring("node:".length()) : id;
        return ROM_CORE_MODULES.contains(name) ? "/rom/lib/" + name : null;
    }

    private static String addJsExtension(String path) {
        return FileSystem.getName(path).contains(".") ? path : path + ".js";
    }

    private static String normalize(String path) {
        return FileSystem.sanitizePath(path, false);
    }

    private boolean exists(String path) {
        var fileSystem = machine.fileSystem();
        if (fileSystem == null) return false;
        try {
            return fileSystem.exists(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    private RuntimeException moduleNotFound(String id) {
        return requireBridge().error("Error", "MODULE_NOT_FOUND: " + id, Map.of("code", "MODULE_NOT_FOUND"));
    }

    private Value compile(String path) {
        var fileSystem = machine.fileSystem();
        if (fileSystem == null) throw moduleNotFound(path);
        String source;
        try (var wrapper = fileSystem.openForRead(normalize(path))) {
            source = new String(Channels.newInputStream(wrapper.get()).readAllBytes(), StandardCharsets.UTF_8);
        } catch (FileSystemException | IOException e) {
            throw moduleNotFound(path);
        }
        // The header is on the first source line, so line numbers in errors match the file.
        var wrapped = "(function (module, exports, require, __filename, __dirname) {" + source + "\n})";
        return Objects.requireNonNull(context).eval(Source.newBuilder("js", wrapped, path).buildLiteral());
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
        host.put("info", fn(args -> info()));
        host.put("listen", fn(args -> {
            process.listen(args[0].asString(), args[1].asBoolean());
            return null;
        }));
        host.put("isNativeEvent", fn(args -> Events.isNative(args[0].asString())));
        host.put("emitOthers", fn(args -> {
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
            process.reportFailure(() -> describe(args[0]));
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
