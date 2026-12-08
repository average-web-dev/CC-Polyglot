// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IArguments;
import dev.averagewebdev.ccrhino.api.scripting.IFunction;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.core.methods.NamedMethod;
import dev.averagewebdev.ccrhino.core.methods.ObjectProperties;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The host bridge of one GraalJS process: native modules and Java objects with script methods become plain JS objects
 * whose functions are JS arrow functions around a {@link HostCall} (made by {@code runtime.js}'s {@code makeObject}), so
 * no {@link ProxyExecutable} or host object ever reaches a script.
 * <p>
 * A call runs the {@link ApiMethod} on the process's thread. A {@link MethodResult} with a destination parks the
 * thread until the machine routes the event ({@link GraalProcess#park}); in the {@code /promises} flavour it returns
 * a promise instead, settled by a task of the process's loop. A {@link ScriptException} becomes a JS {@code Error}
 * with its message and properties; any other exception is logged and becomes
 * {@value #INTERNAL_ERROR_MESSAGE}, without Java names or messages. GraalJS's own exceptions (an interrupt, a cancel,
 * a JS error from a callback) pass through unchanged.
 */
final class GraalBridge {
    private static final Logger LOG = LoggerFactory.getLogger(GraalBridge.class);

    static final String INTERNAL_ERROR_MESSAGE = "Internal error in native method";
    static final String STACK_OVERFLOW_MESSAGE = "Maximum call stack size exceeded";
    /** How deeply host calls may nest in one process (JS → host → JS → …), before Truffle's frames overflow. */
    static final int MAX_HOST_DEPTH = 64;
    private static final String SYNC_SUFFIX = "Sync";

    private final GraalProcess process;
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
    private int nextHandle;
    private int depth;

    GraalBridge(GraalProcess process, Value runtime) {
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
        var promises = name.endsWith(GraalJSMachine.PROMISES_SUFFIX);
        var base = promises ? name.substring(0, name.length() - GraalJSMachine.PROMISES_SUFFIX.length()) : name;
        var api = machine.api(base);
        if (api != null) {
            module = object(api, publicName(base), promises, -1);
            if (module == null) module = values.toJs(Map.of(), false);
            for (var constant : api.getConstants().entrySet()) module.putMember(constant.getKey(), values.toJs(constant.getValue(), false));
        } else {
            var methods = machine.engineModule(base, process);
            if (methods == null) return null;
            module = object(methods, base, promises);
        }
        modules.put(name, module);
        return module;
    }

    /** The name of {@code module} in error messages: the public ROM module around a native {@code internal/<name>}. */
    private static String publicName(String module) {
        return module.startsWith("internal/") ? module.substring("internal/".length()) : module;
    }

    /** A JS object of the script methods of {@code java}, or {@code null} if it has none (see {@code JSObjects.wrap}). */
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

    private static final dev.averagewebdev.ccrhino.api.scripting.IContext NO_CONTEXT = task -> {
        throw new ScriptException("Main-thread tasks cannot be issued here");
    };

    private record Entry(Object target, ApiMethod method, @Nullable NamedMethod<ApiMethod> info) {
    }

    private @Nullable Value object(Object java, @Nullable String module, boolean promises, int handle) {
        var entries = new LinkedHashMap<String, Entry>();
        var found = process.machine.methods().forEachMethod(java, (target, name, method, info) -> entries.put(name, new Entry(target, method, info)));
        if (!found) return null;

        var names = new ArrayList<Object>();
        var calls = new ArrayList<Object>();
        for (var e : entries.entrySet()) {
            var name = e.getKey();
            if (promises) {
                if (entries.containsKey(name + SYNC_SUFFIX)) continue;
                if (name.endsWith(SYNC_SUFFIX) && name.length() > SYNC_SUFFIX.length()) {
                    var base = name.substring(0, name.length() - SYNC_SUFFIX.length());
                    if (entries.containsKey(base)) name = base;
                }
            }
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
        dev.averagewebdev.ccrhino.api.scripting.IContext context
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
            var result = call.method().apply(call.target(), call.context(), new GraalArguments(values, arguments));
            if (result.getDestination() == null) return values.toJsResult(result.getResult(), false);
            return values.toJsResult(process.park(result, call.name()), false);
        } catch (ScriptException e) {
            throw scriptError(e);
        } catch (Throwable e) {
            if (passesThrough(e)) throw sneaky(e);
            if (e instanceof StackOverflowError) throw error("RangeError", STACK_OVERFLOW_MESSAGE, Map.of());
            LOG.error("Unexpected exception in native method {}", call.name(), e);
            throw error("Error", INTERNAL_ERROR_MESSAGE, Map.of());
        }
    }

    private Object callPromise(HostCall call, Value[] arguments) {
        try {
            var result = call.method().apply(call.target(), call.context(), new GraalArguments(values, arguments));
            if (result.getDestination() == null) return resolved.execute(values.toJsResult(result.getResult(), true));
            var id = process.parkPromise(result);
            return deferred.execute(id);
        } catch (ScriptException e) {
            return rejected.execute(errorValue(e));
        } catch (Throwable e) {
            if (passesThrough(e)) throw sneaky(e);
            if (e instanceof StackOverflowError) return rejected.execute(errorValue("RangeError", STACK_OVERFLOW_MESSAGE, Map.of()));
            LOG.error("Unexpected exception in native method {}", call.name(), e);
            return rejected.execute(errorValue("Error", INTERNAL_ERROR_MESSAGE, Map.of()));
        }
    }

    /**
     * Whether a throwable from a host call is GraalJS's own (an interrupt, a cancel, a JS error from a callback) or a
     * fatal VM error, which pass through unchanged; everything else becomes a JS error without Java names.
     */
    static boolean passesThrough(Throwable e) {
        if (e instanceof PolyglotException || e instanceof GraalProcess.Ended) return true;
        if (e instanceof VirtualMachineError && !(e instanceof StackOverflowError)) return true;
        var name = e.getClass().getName();
        return name.startsWith("org.graalvm.") || name.startsWith("com.oracle.");
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(Throwable e) throws T {
        throw (T) e;
    }

    /** Count a call into the host (a native method or a runtime host function): past the limit, a RangeError. */
    void enterHost() {
        if (depth >= MAX_HOST_DEPTH) throw error("RangeError", STACK_OVERFLOW_MESSAGE, Map.of());
        depth++;
    }

    void leaveHost() {
        depth--;
    }

    // ── Errors ──────────────────────────────────────────────────────────────────────

    /** A JS error for a failed native call, to throw at the call site. */
    RuntimeException scriptError(ScriptException e) {
        return errorValue(e).throwException();
    }

    Value errorValue(ScriptException e) {
        var properties = e.getProperties();
        var name = properties.get("name") instanceof String n ? n : "Error";
        return errorValue(name, e.getMessage() != null ? e.getMessage() : "Unknown error", properties);
    }

    RuntimeException error(String name, String message, Map<String, ?> properties) {
        return errorValue(name, message, properties).throwException();
    }

    Value errorValue(String name, String message, Map<String, ?> properties) {
        var props = properties.isEmpty() ? null : values.toJs(withoutName(properties), false);
        return makeError.execute(message, props, name);
    }

    private static Map<String, ?> withoutName(Map<String, ?> properties) {
        if (!properties.containsKey("name")) return properties;
        var copy = new HashMap<String, Object>(properties);
        copy.remove("name");
        return copy;
    }

    /**
     * The arguments of a host call. They are JS values of the process's context, which only its own thread may touch:
     * {@link #escapes()} (called before a main-thread task is issued) converts them all to Java at once.
     */
    static final class GraalArguments implements IArguments {
        private final GraalValues values;
        private final Value[] arguments;
        private final int offset;
        private @Nullable Object @Nullable [] escaped;
        private String @Nullable [] types;

        GraalArguments(GraalValues values, Value[] arguments) {
            this(values, arguments, 0, null, null);
        }

        private GraalArguments(GraalValues values, Value[] arguments, int offset, @Nullable Object @Nullable [] escaped, String @Nullable [] types) {
            this.values = values;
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
            return escaped != null ? escaped[offset + index] : values.toJava(arguments[offset + index]);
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
            return count == 0 ? this : new GraalArguments(values, arguments, offset + count, escaped, types);
        }

        @Override
        public void escapes() throws ScriptException {
            if (escaped != null) return;
            var converted = new Object[arguments.length];
            var names = new String[arguments.length];
            for (var i = 0; i < arguments.length; i++) {
                var value = values.toJava(arguments[i]);
                // A function cannot be called from another thread: it is dropped, as an unsupported value.
                converted[i] = value instanceof GraalValues.Function ? null : value;
                names[i] = values.typeOf(arguments[i]);
            }
            escaped = converted;
            types = names;
        }
    }
}
