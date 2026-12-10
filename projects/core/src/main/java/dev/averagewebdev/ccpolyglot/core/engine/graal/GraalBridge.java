// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptCallback;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.host.NativeError;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The host bridge of one GraalJS process: native modules and Java objects with script methods become plain JS objects
 * whose functions are JS arrow functions around a {@link HostCall} (made by {@code runtime.js}'s {@code makeObject}), so
 * no {@link ProxyExecutable} or host object ever reaches a script.
 * <p>
 * A call runs the {@link ApiMethod} on the process's thread. A {@link MethodResult} with a destination parks the
 * thread until the machine routes the event ({@link HostProcess#park}); in the {@code /promises} flavour it returns
 * a promise instead, settled by a task of the process's loop. Failures are mapped once, by {@link NativeError#of}; the
 * bridge only turns the {@link ScriptError} into a JS error ({@link #errorValue}). GraalJS's own exceptions (an interrupt, a cancel, a JS error
 * from a callback) pass through unchanged.
 */
final class GraalBridge {
    static final String INTERNAL_ERROR_MESSAGE = NativeError.INTERNAL_MESSAGE;
    /** The language id whose {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptName} overrides apply here. */
    static final String LANGUAGE = "js";
    /** How deeply host calls may nest in one process (JS → host → JS → …), before Truffle's frames overflow. */
    static final int MAX_HOST_DEPTH = 64;

    private final HostProcess process;
    final Value runtime;
    final GraalValues values;
    private final Value makeObject;
    private final Value makeFunction;
    private final Value makeError;
    private final Value deferred;
    private final Value resolved;
    private final Value rejected;
    private final Value handleOf;
    private final Map<String, Value> modules = new HashMap<>();
    private final Map<Integer, WeakReference<Object>> handles = new HashMap<>();
    /** The calls of pending promise operations, by operation id: their argument errors are worded from them. */
    private final Map<Integer, PendingCall> pendingCalls = new HashMap<>();

    private record PendingCall(String name, Value[] arguments) {
    }
    private int nextHandle;
    private int depth;

    GraalBridge(HostProcess process, Value runtime) {
        this.process = process;
        this.runtime = runtime;
        values = new GraalValues(this, runtime);
        makeObject = runtime.getMember("makeObject");
        makeFunction = runtime.getMember("makeFunction");
        makeError = runtime.getMember("makeError");
        deferred = runtime.getMember("deferred");
        resolved = runtime.getMember("resolved");
        rejected = runtime.getMember("rejected");
        handleOf = runtime.getMember("handleOf");
    }

    // ── Modules and objects ─────────────────────────────────────────────────────────

    /** The native module {@code name} (an API or its {@code /promises} flavour), built on first use. */
    @Nullable Value module(String name) {
        var module = modules.get(name);
        if (module != null) return module;
        var machine = process.machine;
        var promises = name.endsWith(GraalJSRuntime.PROMISES_SUFFIX);
        var base = promises ? name.substring(0, name.length() - GraalJSRuntime.PROMISES_SUFFIX.length()) : name;
        var api = machine.api(base);
        if (api != null) {
            module = object(api, publicName(base), promises, -1);
            if (module == null) module = values.toJs(Map.of(), false);
            for (var constant : api.getConstants().entrySet()) module.putMember(constant.getKey(), values.toJs(constant.getValue(), false));
        } else {
            if (!GraalJSRuntime.KERNEL_MODULE.equals(base)) return null;
            var methods = GraalKernelModule.build(machine, process);
            module = object(methods, base, promises);
        }
        modules.put(name, module);
        return module;
    }

    /** The name of {@code module} in error messages: the public ROM module around a native {@code internal/<name>}. */
    private static String publicName(String module) {
        return module.startsWith("internal/") ? module.substring("internal/".length()) : module;
    }

    /** A JS object of the script methods of {@code java}, or {@code null} if it has none */
    @Nullable Value wrap(Object java, boolean promises) {
        var handle = registerHandle(java);
        var object = object(java, null, promises, handle);
        if (object == null) {
            handles.remove(handle);
            return null;
        }
        return object;
    }

    /** A JS function around a function returned from Java. */
    Value function(IFunction function) {
        var call = new HostCall(this, (target, context, args) -> function.call(args), function, "function", false, NO_CONTEXT);
        return makeFunction.execute("function", call);
    }

    private static final dev.averagewebdev.ccpolyglot.api.scripting.IContext NO_CONTEXT = task -> {
        throw new ScriptException("Main-thread tasks cannot be issued here");
    };

    private record Entry(Object target, ApiMethod method, @Nullable NamedMethod<ApiMethod> info) {
    }

    private @Nullable Value object(Object java, @Nullable String module, boolean promises, int handle) {
        var entries = new LinkedHashMap<String, Entry>();
        var renamed = new HashSet<Object>();
        var found = process.machine.methods().forEachMethod(java, (target, name, method, info) -> {
            var names = info == null ? null : info.namesIn(LANGUAGE);
            if (names == null) {
                entries.put(name, new Entry(target, method, info));
            } else if (renamed.add(method)) {
                // Every alias entry of the method carries the same override: its names are added once.
                for (var languageName : names) entries.put(languageName, new Entry(target, method, info));
            }
        });
        if (!found) return null;

        var names = new ArrayList<Object>();
        var calls = new ArrayList<Object>();
        for (var e : entries.entrySet()) {
            var name = e.getKey();
            var entry = e.getValue();
            names.add(name);
            calls.add(new HostCall(this, entry.method(), entry.target(), module == null ? name : module + "." + name, promises,
                process.machine.context()));
        }

        Value props = null;
        if (java instanceof ObjectProperties properties) {
            props = values.toJs(properties.getScriptProperties(), false);
        }
        return makeObject.execute(ProxyArray.fromList(names), ProxyArray.fromList(calls), props, handle);
    }

    /** A JS object of engine functions (the GraalJS engine's own modules, e.g. {@code internal/kernel}). */
    private Value object(Map<String, ApiMethod> methods, String module, boolean promises) {
        var names = new ArrayList<Object>();
        var calls = new ArrayList<Object>();
        for (var e : methods.entrySet()) {
            names.add(e.getKey());
            calls.add(new HostCall(this, e.getValue(), methods, module + "." + e.getKey(), promises, process.machine.context()));
        }
        return makeObject.execute(ProxyArray.fromList(names), ProxyArray.fromList(calls), null, -1);
    }

    private int registerHandle(Object java) {
        if ((nextHandle & 255) == 255) handles.values().removeIf(ref -> ref.get() == null);
        var id = nextHandle++;
        handles.put(id, new WeakReference<>(java));
        return id;
    }

    /** The Java object behind a JS object made by {@link #wrap}, or {@code null}. */
    @Nullable Object handleTarget(@Nullable Value value) {
        if (value == null || value.isNull()) return null;
        var id = handleOf.execute(value).asInt();
        if (id < 0) return null;
        var ref = handles.get(id);
        return ref == null ? null : ref.get();
    }

    // ── Calls ───────────────────────────────────────────────────────────────────────

    /** A host function: an {@link ApiMethod} on its target. Only ever reachable through a JS wrapper function. */
    record HostCall(
        GraalBridge bridge, ApiMethod method, Object target, String name, boolean promises,
        dev.averagewebdev.ccpolyglot.api.scripting.IContext context
    ) implements ProxyExecutable {
        @Override
        public Object execute(Value... arguments) {
            return bridge.call(this, arguments);
        }
    }

    private Object call(HostCall call, Value[] arguments) {
        enterHost();
        process.enterHostCall();
        Object result;
        try {
            result = call.promises() ? callPromise(call, arguments) : callBlocking(call, arguments);
        } finally {
            process.leaveHostCall();
            leaveHost();
        }
        // A process that ended itself (process.exit, a signal it sent itself) does not return to its code.
        process.afterHostCall();
        return result;
    }

    private Object callBlocking(HostCall call, Value[] arguments) {
        try {
            var result = call.method().apply(call.target(), call.context(), new GraalArguments(this, arguments));
            if (result.getDestination() == null) return values.toJsResult(result.getResult(), false);
            return values.toJsResult(process.park(result, call.name()), false);
        } catch (Throwable e) {
            var error = NativeError.of(e, "native method " + call.name());
            if (error == null) throw NativeError.sneaky(e);
            throw errorValue(error, call.name(), arguments).throwException();
        }
    }

    private Object callPromise(HostCall call, Value[] arguments) {
        try {
            var result = call.method().apply(call.target(), call.context(), new GraalArguments(this, arguments));
            if (result.getDestination() == null) return resolved.execute(values.toJsResult(result.getResult(), true));
            var id = process.parkPromise(result);
            pendingCalls.put(id, new PendingCall(call.name(), arguments));
            return deferred.execute(id);
        } catch (Throwable e) {
            var error = NativeError.of(e, "native method " + call.name());
            if (error == null) throw NativeError.sneaky(e);
            return rejected.execute(errorValue(error, call.name(), arguments));
        }
    }

    /**
     * The JS value a settled promise operation hands its promise: its result, or the error, worded (for an argument
     * error) from the call that started it.
     */
    Value settled(int id, @Nullable ScriptException error, @Nullable Object @Nullable [] result) {
        var call = pendingCalls.remove(id);
        if (error == null) return values.toJsResult(result, true);
        var scriptError = NativeError.of(error);
        return call == null ? errorValue(scriptError) : errorValue(scriptError, call.name(), call.arguments());
    }

    /** Throw {@code e} into the guest: as its {@link ScriptError}, or unchanged if it is the engine's own. */
    RuntimeException guestError(Throwable e, String where) {
        var error = NativeError.of(e, where);
        if (error == null) throw NativeError.sneaky(e);
        return errorValue(error).throwException();
    }

    /** Count a call into the host (a native method or a runtime host function): past the limit, a RangeError. */
    void enterHost() {
        if (depth >= MAX_HOST_DEPTH) throw error(NativeError.STACK_OVERFLOW);
        depth++;
    }

    void leaveHost() {
        depth--;
    }

    // ── Errors ──────────────────────────────────────────────────────────────────────

    /** A JS error for a failed native call, to throw at the call site. */
    RuntimeException scriptError(ScriptException e) {
        return error(NativeError.of(e));
    }

    RuntimeException error(ScriptError error) {
        return errorValue(error).throwException();
    }

    /**
     * The JS error for {@code error}: the binding's only error mapping. The class follows the kind, as Node's errors
     * do: argument type and value errors are {@code TypeError}s, range and limit errors {@code RangeError}s, the rest
     * {@code Error}s; a failed structured clone is a {@code DataCloneError} ({@code code} 25). The code and the fields
     * become properties.
     */
    Value errorValue(ScriptError error) {
        return errorValue(error, null, null);
    }

    /**
     * {@link #errorValue(ScriptError)} for a failed call of {@code function} with {@code arguments}: an argument error
     * is worded as Node's ({@link GraalArgumentErrors}), with only its {@code code} as a property.
     */
    Value errorValue(ScriptError error, @Nullable String function, Value @Nullable [] arguments) {
        var argument = GraalArgumentErrors.render(error, function == null ? "function" : function, arguments);
        if (argument != null) {
            return makeError.execute(argument.message(), values.toJs(Map.of("code", argument.code()), false), argument.className());
        }

        String name;
        Object code = error.code();
        if (GraalValues.DATA_CLONE_CODE.equals(code)) {
            name = "DataCloneError";
            code = DATA_CLONE_ERR;
        } else {
            name = switch (error.kind()) {
                case ARGUMENT_TYPE, ARGUMENT_VALUE -> "TypeError";
                case ARGUMENT_RANGE, LIMIT -> "RangeError";
                default -> "Error";
            };
        }
        Value fields = null;
        if (code != null || !error.fields().isEmpty()) {
            var properties = new LinkedHashMap<String, Object>();
            if (code != null) properties.put("code", code);
            properties.putAll(error.fields());
            fields = values.toJs(properties, false);
        }
        return makeError.execute(error.message(), fields, name);
    }

    /** {@code DOMException.DATA_CLONE_ERR}. */
    private static final int DATA_CLONE_ERR = 25;

    /** The process this bridge belongs to. */
    HostProcess process() {
        return process;
    }

    /**
     * The arguments of a host call. They are JS values of the process's context, which only its own thread may touch:
     * {@link #escapes()} (called before a main-thread task is issued) converts them all to Java at once. Converted
     * arguments are kept, so choosing an overload and reading the argument convert it once.
     */
    static final class GraalArguments implements IArguments {
        private static final Object UNSET = new Object();

        private final GraalBridge bridge;
        private final GraalValues values;
        private final Value[] arguments;
        private final int offset;
        private @Nullable Object @Nullable [] escaped;
        private String @Nullable [] types;
        private @Nullable Object @Nullable [] converted;

        GraalArguments(GraalBridge bridge, Value[] arguments) {
            this(bridge, arguments, 0, null, null);
        }

        private GraalArguments(GraalBridge bridge, Value[] arguments, int offset, @Nullable Object @Nullable [] escaped, String @Nullable [] types) {
            this.bridge = bridge;
            this.values = bridge.values;
            this.arguments = arguments;
            this.offset = offset;
            this.escaped = escaped;
            this.types = types;
        }

        @Override
        public int count() {
            return arguments.length - offset;
        }

        @Override
        public @Nullable Object get(int index) throws ScriptException {
            if (index < 0 || index >= count()) return null;
            var escaped = this.escaped;
            return escaped != null ? escaped[offset + index] : convert(offset + index);
        }

        private @Nullable Object convert(int absolute) throws ScriptException {
            var converted = this.converted;
            if (converted == null) {
                converted = this.converted = new Object[arguments.length];
                Arrays.fill(converted, UNSET);
            }
            var value = converted[absolute];
            if (value == UNSET) value = converted[absolute] = values.toJava(arguments[absolute]);
            return value;
        }

        @Override
        public ScriptValue.Type typeOf(int index) throws ScriptException {
            var value = get(index);
            return value instanceof GraalValues.Function ? ScriptValue.Type.FUNCTION : ScriptValue.typeOf(value);
        }

        @Override
        public ScriptValue getValue(int index) throws ScriptException {
            if (index < 0 || index >= count()) return Absent.INSTANCE;
            var escaped = this.escaped;
            return escaped != null ? ScriptValue.from(escaped[offset + index])
                : values.toValue(arguments[offset + index], GraalValues.Mode.ARGUMENT);
        }

        @Override
        public ScriptCallback<Object> getCallback(int index) throws ScriptException {
            if (!(get(index) instanceof GraalValues.Function function)) throw ScriptValues.badArgumentOf(this, index, "function");
            return new GraalCallback(bridge, function.value());
        }

        /** The unconverted JS value of an argument ({@code null} if missing). */
        @Nullable Value raw(int index) {
            if (escaped != null) throw new IllegalStateException("Arguments escaped: their JS values are gone");
            return index < 0 || index >= count() ? null : arguments[offset + index];
        }

        @Override
        public String getType(int index) {
            if (index < 0 || index >= count()) return "undefined";
            var types = this.types;
            return types != null ? types[offset + index] : values.typeOf(arguments[offset + index]);
        }

        @Override
        public IArguments drop(int count) {
            if (count < 0) throw new IllegalArgumentException("count cannot be negative");
            return count == 0 ? this : new GraalArguments(bridge, arguments, offset + count, escaped, types);
        }

        @Override
        public void escapes() throws ScriptException {
            if (escaped != null) return;
            var converted = new Object[arguments.length];
            var names = new String[arguments.length];
            for (var i = 0; i < arguments.length; i++) {
                var value = convert(i);
                // A function cannot be called from another thread: it is dropped, as an unsupported value.
                converted[i] = value instanceof GraalValues.Function ? null : value;
                names[i] = values.typeOf(arguments[i]);
            }
            escaped = converted;
            types = names;
        }
    }
}
