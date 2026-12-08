// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.engine.graal;

import dan200.computercraft.api.scripting.ObjectArguments;
import dan200.computercraft.api.scripting.ScriptException;
import dan200.computercraft.core.engine.MachineEnvironment;
import dan200.computercraft.core.methods.ApiMethod;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.*;

/**
 * Exposes native modules and the objects their methods return to GraalJS, as {@link ProxyObject}s of
 * {@link ProxyExecutable}s (the context has no host access at all).
 * <p>
 * Values are copied: JS objects become {@link LinkedHashMap}s, JS arrays maps with 1-based {@link Long} keys (as
 * {@code JSValues} does for Rhino), numbers {@link Double}s; Java maps, collections and records become plain JS
 * objects and arrays, binary data an array of byte values. Methods that would block (a {@code MethodResult} with a
 * destination) are refused: the prototype has no continuation replacement yet.
 */
final class GraalBridge {
    private static final Logger LOG = LoggerFactory.getLogger(GraalBridge.class);
    private static final int MAX_DEPTH = 64;

    private final MachineEnvironment environment;
    private final Value newError;

    GraalBridge(Context context, MachineEnvironment environment) {
        this.environment = environment;
        newError = context.eval("js", "(function (message, props) { var e = new Error(message); Object.assign(e, props); return e; })");
    }

    /** The JS object for a native module (an {@code IComputerAPI}). */
    ProxyObject module(Object api) {
        return methods(api, "native module");
    }

    private ProxyObject methods(Object target, String what) {
        var members = new LinkedHashMap<String, Object>();
        environment.luaMethods().forEachMethod(target, (object, name, method, info) -> members.put(name, function(object, name, method)));
        if (members.isEmpty()) LOG.debug("No script methods on {} {}", what, target.getClass().getName());
        return ProxyObject.fromMap(members);
    }

    private ProxyExecutable function(Object target, String name, ApiMethod method) {
        return args -> {
            var javaArgs = new Object[args.length];
            for (int i = 0; i < args.length; i++) javaArgs[i] = toJava(args[i], 0);
            dan200.computercraft.api.scripting.MethodResult result;
            try {
                result = method.apply(target, environment.context(), new ObjectArguments(javaArgs));
            } catch (ScriptException e) {
                throw error(e.getMessage() == null ? "Unknown error" : e.getMessage(), e);
            } catch (RuntimeException e) {
                LOG.error("Unexpected exception in native method {}", name, e);
                throw error("Internal error in " + name, null);
            }
            if (result.getDestination() != null) {
                throw error(name + " blocks, which the GraalJS prototype does not support yet", null);
            }
            var values = result.getResult();
            return values == null || values.length == 0 ? null : toJs(values[0], 0);
        };
    }

    /** A JS {@code Error}, thrown into the calling script (catchable there like any JS error). */
    private RuntimeException error(String message, @Nullable ScriptException cause) {
        var props = new LinkedHashMap<String, Object>();
        if (cause != null) {
            for (var entry : cause.getProperties().entrySet()) props.put(entry.getKey(), toJs(entry.getValue(), 0));
        }
        throw newError.execute(message, ProxyObject.fromMap(props)).throwException();
    }

    @Nullable
    Object toJs(@Nullable Object value, int depth) {
        if (value == null || value instanceof String || value instanceof Boolean) return value;
        if (value instanceof Number number) return number instanceof Double || number instanceof Float ? number.doubleValue() : number;
        if (value instanceof Character c) return c.toString();
        if (value instanceof Enum<?> e) return e.name();
        if (value instanceof Optional<?> optional) return toJs(optional.orElse(null), depth);
        if (depth > MAX_DEPTH) return null;
        if (value instanceof byte[] bytes) return bytes(ByteBuffer.wrap(bytes));
        if (value instanceof ByteBuffer buffer) return bytes(buffer.duplicate());
        if (value instanceof Map<?, ?> map) {
            var out = new LinkedHashMap<String, Object>();
            for (var entry : map.entrySet()) out.put(String.valueOf(entry.getKey()), toJs(entry.getValue(), depth + 1));
            return ProxyObject.fromMap(out);
        }
        if (value instanceof Collection<?> collection) {
            var out = new ArrayList<Object>(collection.size());
            for (var item : collection) out.add(toJs(item, depth + 1));
            return ProxyArray.fromList(out);
        }
        if (value instanceof Object[] array) return toJs(Arrays.asList(array), depth);
        if (value instanceof Record record) {
            var out = new LinkedHashMap<String, Object>();
            for (var component : record.getClass().getRecordComponents()) {
                try {
                    out.put(component.getName(), toJs(component.getAccessor().invoke(record), depth + 1));
                } catch (ReflectiveOperationException e) {
                    LOG.error("Cannot read record component {}", component, e);
                }
            }
            return ProxyObject.fromMap(out);
        }
        // Handles and other objects with script methods (e.g. a TTY or a pipe).
        return methods(value, "object");
    }

    private static Object bytes(ByteBuffer buffer) {
        var out = new ArrayList<Object>(buffer.remaining());
        while (buffer.hasRemaining()) out.add(buffer.get() & 0xFF);
        return ProxyArray.fromList(out);
    }

    @Nullable
    static Object toJava(Value value, int depth) {
        if (value.isNull()) return null;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isNumber()) return value.asDouble();
        if (value.isString()) return value.asString();
        if (depth > MAX_DEPTH) return null;
        if (value.hasArrayElements()) {
            var out = new LinkedHashMap<Object, Object>();
            for (long i = 0; i < value.getArraySize(); i++) out.put(i + 1, toJava(value.getArrayElement(i), depth + 1));
            return out;
        }
        if (value.canExecute()) return null;
        if (value.hasMembers()) {
            var out = new LinkedHashMap<Object, Object>();
            for (var key : value.getMemberKeys()) out.put(key, toJava(value.getMember(key), depth + 1));
            return out;
        }
        return null;
    }
}
