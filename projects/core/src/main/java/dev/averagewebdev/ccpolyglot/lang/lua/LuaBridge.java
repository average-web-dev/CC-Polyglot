// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.host.NativeError;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShift;
import dev.averagewebdev.ccpolyglot.core.methods.ValueArguments;
import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaString;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.Varargs;
import org.squiddev.cobalt.debug.DebugHelpers;
import org.squiddev.cobalt.function.LibFunction;
import org.squiddev.cobalt.function.VarArgFunction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The natives of a Lua process: an {@link dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI} as a table of
 * functions ({@link #module}), and the objects native methods return ({@link Handle}s) as tables of their methods,
 * called with {@code :} ({@code handle:readLine()}, Q27 of 20.L) or with a dot as in CC ({@code handle.readLine()}).
 * <p>
 * A call converts its arguments on the process's thread ({@link LuaValues}, as the JS binding does since 19.4). A
 * blocking call parks the process until the host completes it ({@link HostProcess#park}), as in JS (Q22 of 20.L);
 * {@link #callAsync} starts it without waiting ({@code internal/loop.call}), settled later as a task of the loop.
 * Results are CC's: one value per result, an {@link Outcome.Nothing} as {@code value, reason}
 * ({@code false, "Nothing to dig here"}, D9). A failed call raises an error object ({@link #errorObject}: name, code,
 * message in Lua's words, fields and traceback), whose {@code tostring} is {@code name: message}
 * ({@code TypeError: bad argument #1 to 'open' (string expected, got nil)}; Q12 of Phase 20, Q26 of 20.L).
 */
final class LuaBridge {
    /** The language whose names {@code @ScriptFunction(names = …)} may override. */
    static final String LANGUAGE = "lua";
    /** Lua counts indices and positions from 1 (Q25 of 20.L): {@code @Index} values are shifted at the boundary. */
    static final int INDEX_BASE = 1;
    /** Where an error object keeps its text (in its hidden metatable), for messages made in Java. */
    private static final String TEXT_KEY = "__text";

    private final HostProcess process;
    private final LuaState state;
    private final LuaValues values;
    private final Map<String, LuaTable> modules = new HashMap<>();

    /**
     * The Java object behind each handle table, kept on the Java side only: nothing in Lua leads to it, not even
     * {@code debug.getmetatable} (which ignores {@code __metatable}). Tables compare by identity; a table no script
     * holds any more drops its entry.
     */
    private final Map<LuaTable, Object> handles = Collections.synchronizedMap(new WeakHashMap<>());

    LuaBridge(HostProcess process, LuaState state) {
        this.process = process;
        this.state = state;
        values = new LuaValues(new LuaValues.Handles() {
            @Override
            public LuaValue toLua(Handle handle) throws LuaError {
                var table = wrap(handle.target());
                if (table == null) throw new LuaError("Cannot convert a " + handle.target().getClass().getSimpleName() + " to Lua");
                return table;
            }

            @Override
            public @Nullable Object target(LuaTable table) {
                return handleTarget(table);
            }

            @Override
            public LuaValue function(IFunction function, @Nullable LuaTable owner) {
                return new JavaFunction(function, owner);
            }
        });
    }

    LuaValues values() {
        return values;
    }

    /** The native module {@code name} as a table, built on first use; {@code null} if the computer has no such API. */
    @Nullable LuaTable module(String name) throws LuaError {
        var module = modules.get(name);
        if (module != null) return module;
        var api = process.machine.api(name);
        if (api == null) return null;
        module = object(api, publicName(name));
        if (module == null) module = new LuaTable();
        for (var constant : api.getConstants().entrySet()) {
            module.rawset(constant.getKey(), toLua(constant.getValue()));
        }
        modules.put(name, module);
        return module;
    }

    /** The name of {@code module} in error messages: the public module around a native {@code internal/<name>}. */
    private static String publicName(String module) {
        return module.startsWith("internal/") ? module.substring("internal/".length()) : module;
    }

    /** The table of the script methods of {@code java}, or {@code null} if it has none. */
    private @Nullable LuaTable wrap(Object java) throws LuaError {
        var table = object(java, null);
        if (table == null) return null;
        if (java instanceof ObjectProperties properties) {
            for (var property : properties.getScriptProperties().entrySet()) {
                table.rawset(property.getKey(), toLua(property.getValue()));
            }
        }
        handles.put(table, java);
        return table;
    }

    private @Nullable Object handleTarget(LuaTable table) {
        return handles.get(table);
    }

    /** A script method; {@code cloned} / {@code bytes}: the positions of its {@code @Cloned} and bytes parameters. */
    private record Entry(Object target, ApiMethod method, String name, Set<Integer> cloned, Set<Integer> bytes) {
    }

    private @Nullable LuaTable object(Object java, @Nullable String module) {
        var entries = new LinkedHashMap<String, Entry>();
        var found = process.machine.methods().forEachMethod(java, (target, name, method, info) -> {
            var names = info == null ? null : info.namesIn(LANGUAGE);
            for (var luaName : names == null ? List.of(name) : names) {
                entries.put(luaName, new Entry(target, method, module == null ? luaName : module + "." + luaName,
                    info == null ? Set.of() : info.cloned(), info == null ? Set.of() : info.bytes()));
            }
        });
        if (!found) return null;
        var table = new LuaTable(0, entries.size());
        var context = process.machine.context();
        for (var entry : entries.entrySet()) {
            // A handle's methods take ":" (Q27 of 20.L): called with the handle first, they drop it.
            table.rawset(entry.getKey(), new Native(entry.getValue(), context, module == null ? table : null));
        }
        return table;
    }

    // ── Calls ───────────────────────────────────────────────────────────────────────

    /** A native method as a Lua function: a blocking call parks the process until it is done, as in JS (Q22). */
    private final class Native extends VarArgFunction {
        private final Entry entry;
        private final IContext context;
        /** The handle whose method this is, or {@code null} for a module's function. */
        private final @Nullable LuaTable self;

        Native(Entry entry, IContext context, @Nullable LuaTable self) {
            this.entry = entry;
            this.context = context;
            this.self = self;
        }

        /** The arguments without the handle, for a method called with {@code :}. */
        Varargs withoutSelf(Varargs args) {
            return self != null && args.count() > 0 && args.first() == self ? args.subargs(2) : args;
        }

        @Override
        protected Varargs invoke(LuaState state, Varargs given) throws LuaError {
            var args = withoutSelf(given);
            @Nullable Object @Nullable [] values;
            process.enterHostCall();
            try {
                var result = entry.method().apply(entry.target(), context, arguments(args, entry));
                values = result.getDestination() == null ? result.getResult() : process.park(result, entry.name());
            } catch (Throwable e) {
                throw failure(e, entry.name());
            } finally {
                process.leaveHostCall();
            }
            // A process that ended itself (os.exit, a signal it sent itself) does not return to its code.
            process.afterHostCall();
            return results(values);
        }
    }

    /**
     * A Java function in a returned value ({@code isFile} of {@code fs.stat}'s result) as a Lua function. As a field
     * of a table it takes ":" too: called with that table first, it drops it.
     */
    private final class JavaFunction extends VarArgFunction {
        private static final String NAME = "function";
        private final IFunction function;
        private final @Nullable LuaTable self;

        JavaFunction(IFunction function, @Nullable LuaTable self) {
            this.function = function;
            this.self = self;
        }

        @Override
        protected Varargs invoke(LuaState state, Varargs given) throws LuaError {
            var args = self != null && given.count() > 0 && given.first() == self ? given.subargs(2) : given;
            @Nullable Object @Nullable [] results;
            process.enterHostCall();
            try {
                var count = args.count();
                var converted = new ScriptValue[count];
                var types = new String[count];
                for (var i = 0; i < count; i++) {
                    converted[i] = values.toValue(args.arg(i + 1));
                    types[i] = args.arg(i + 1).typeName();
                }
                var result = function.call(new ValueArguments(converted, types, null, INDEX_BASE));
                results = result.getDestination() == null ? result.getResult() : process.park(result, NAME);
            } catch (Throwable e) {
                throw failure(e, NAME);
            } finally {
                process.leaveHostCall();
            }
            process.afterHostCall();
            return results(results);
        }
    }

    /**
     * Call a native function without blocking ({@code internal/loop.call}): {@code true, results…} when it is done at
     * once, else {@code false, id}, and the guest settles operation {@code id} later ({@link LuaGuest#settle}).
     */
    Varargs callAsync(Varargs args) throws LuaError {
        if (!(args.first() instanceof Native call)) {
            throw new LuaError("bad argument #2 to 'call' (native function expected, got " + args.first().typeName() + ")");
        }
        var entry = call.entry;
        Varargs out;
        process.enterHostCall();
        try {
            var result = entry.method().apply(entry.target(), call.context, arguments(call.withoutSelf(args.subargs(2)), entry));
            out = result.getDestination() == null
                ? ValueFactory.varargsOf(Constants.TRUE, results(result.getResult()))
                : ValueFactory.varargsOf(Constants.FALSE, ValueFactory.valueOf(process.parkPromise(result)));
        } catch (Throwable e) {
            throw failure(e, entry.name());
        } finally {
            process.leaveHostCall();
        }
        process.afterHostCall();
        return out;
    }

    /** The name of the native function behind {@code value}, for a settled operation's error, or {@code null}. */
    static @Nullable String nativeName(LuaValue value) {
        return value instanceof Native call ? call.entry.name() : null;
    }

    /** The Lua error of a failed native call (an error object), or the exception again if it is not a script error. */
    LuaError failure(Throwable e, String function) throws LuaError {
        var error = NativeError.of(e, "native method " + function);
        if (error == null) throw NativeError.sneaky(e);
        return new LuaError(errorObject(error, function));
    }

    /**
     * The arguments of a call. Where the method takes bytes, a Lua string is passed as its bytes, even when it is
     * valid UTF-8: as text, native code would read it as Latin-1 ({@code IArguments.getBytes}).
     */
    private ValueArguments arguments(Varargs args, Entry entry) throws ScriptException {
        var count = args.count();
        var converted = new ScriptValue[count];
        var types = new String[count];
        for (var i = 0; i < count; i++) {
            var argument = args.arg(i + 1);
            converted[i] = entry.bytes().contains(i) && argument instanceof LuaString string
                ? Bytes.of(LuaValues.bytes(string)) : values.toValue(argument);
            types[i] = argument.typeName();
            if (entry.cloned().contains(i)) checkCloneable(converted[i]);
        }
        return new ValueArguments(converted, types, null, INDEX_BASE);
    }

    /** The neutral code of a failed structured clone (a function in a value that crosses to another process). */
    static final String DATA_CLONE_CODE = "ERR_DATA_CLONE";

    /** A {@code @Cloned} argument is data: a function in it cannot be sent. */
    private static void checkCloneable(ScriptValue value) throws ScriptException {
        switch (value) {
            case Callable ignored -> throw new ScriptException(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE,
                DATA_CLONE_CODE, "a function cannot be sent to another process"));
            case ListValue list -> {
                for (var item : list.items()) checkCloneable(item);
            }
            case MapValue map -> {
                for (var item : map.entries().values()) checkCloneable(item);
            }
            default -> {
            }
        }
    }

    /** The results of a native call as Lua values: one per result, a "nothing to do" outcome as value and reason. */
    Varargs results(@Nullable Object @Nullable [] results) throws LuaError {
        if (results == null || results.length == 0) return Constants.NONE;
        var out = new ArrayList<LuaValue>(results.length + 1);
        for (var result : results) {
            if (result instanceof Outcome.Nothing<?> nothing) {
                out.add(toLua(nothing.value()));
                out.add(ValueFactory.valueOf(nothing.reason()));
            } else {
                out.add(toLua(result instanceof Outcome<?> outcome ? outcome.value() : result));
            }
        }
        return ValueFactory.varargsOf(out);
    }

    LuaValue toLua(@Nullable Object java) throws LuaError {
        if (java instanceof Optional<?> optional) java = optional.orElse(null);
        if (java == null || java instanceof Absent) return Constants.NIL;
        try {
            return values.toLua(ScriptValue.from(java));
        } catch (ScriptException e) {
            throw new LuaError(e.getMessage());
        }
    }

    // ── Errors ──────────────────────────────────────────────────────────────────────

    /**
     * A native failure as Lua sees it (Q26 of 20.L): a table with {@code name} (as JS's error class: {@code TypeError},
     * {@code RangeError}, {@code DataCloneError}, else {@code Error}), {@code code} (an argument error without one gets
     * JS's: {@code ERR_INVALID_ARG_TYPE}, {@code ERR_INVALID_ARG_VALUE}, {@code ERR_OUT_OF_RANGE}), {@code message} in
     * Lua's words ({@link #message}), {@code kind} ({@link ScriptError.Kind} by name), the error's fields, and
     * {@code traceback}, the Lua stack where it was raised. Its {@code tostring} is {@code name: message}. The
     * metatable is hidden.
     */
    LuaTable errorObject(ScriptError error, String function) throws LuaError {
        error = IndexShift.rangeError(error, INDEX_BASE);
        var object = new LuaTable();
        for (var field : error.fields().entrySet()) object.rawset(LuaValues.utf8(field.getKey()), values.toLua(field.getValue()));
        var name = errorName(error);
        var message = message(error, function);
        object.rawset("name", LuaValues.utf8(name));
        object.rawset("kind", ValueFactory.valueOf(error.kind().name()));
        var code = errorCode(error);
        if (code != null) object.rawset("code", LuaValues.utf8(code));
        object.rawset("message", LuaValues.utf8(message));
        var traceback = DebugHelpers.traceback(state.getCurrentThread(), 0);
        if (traceback.contains("\n")) object.rawset("traceback", LuaValues.utf8(traceback));
        var text = LuaValues.utf8(name + ": " + message);
        var meta = new LuaTable();
        meta.rawset(TEXT_KEY, text);
        meta.rawset("__tostring", LibFunction.create((s, self) -> text));
        meta.rawset("__metatable", ValueFactory.valueOf(false));
        object.setMetatable(null, meta);
        return object;
    }

    /** The error's name, as JS's error class for it. */
    static String errorName(ScriptError error) {
        if (DATA_CLONE_CODE.equals(error.code())) return "DataCloneError";
        return switch (error.kind()) {
            case ARGUMENT_TYPE, ARGUMENT_VALUE -> "TypeError";
            case ARGUMENT_RANGE, LIMIT -> "RangeError";
            default -> "Error";
        };
    }

    /** The error's code: its own, or for an argument error JS's ({@code ERR_INVALID_ARG_TYPE} &amp; co.). */
    static @Nullable String errorCode(ScriptError error) {
        if (error.code() != null) return error.code();
        return switch (error.kind()) {
            case ARGUMENT_TYPE -> "ERR_INVALID_ARG_TYPE";
            case ARGUMENT_VALUE -> "ERR_INVALID_ARG_VALUE";
            case ARGUMENT_RANGE -> "ERR_OUT_OF_RANGE";
            default -> null;
        };
    }

    /** The text of an error value raised in Lua: an error object's message, a string, or what Lua prints for it. */
    static String errorText(@Nullable LuaValue value, @Nullable String fallback) {
        if (value instanceof LuaTable table && table.getMetatable(null) instanceof LuaTable meta
            && meta.rawget(TEXT_KEY) instanceof LuaString text) {
            return LuaValues.text(text);
        }
        if (value != null && (value.isString() || value.isNumber())) return LuaValues.text(value);
        if (value != null && !value.isNil()) return "(error object is a " + value.typeName() + " value)";
        return fallback == null ? "error" : fallback;
    }

    /** The outcome of a settled operation: {@code true, results…} or {@code false, error object}. */
    Varargs settled(@Nullable ScriptException error, @Nullable Object @Nullable [] results, String function) throws LuaError {
        if (error != null) return ValueFactory.varargsOf(Constants.FALSE, errorObject(error.getError(), function));
        return ValueFactory.varargsOf(Constants.TRUE, results(results));
    }

    /**
     * The Lua message of a failed native call: argument errors in CC's words
     * ({@code bad argument #2 to 'open' (string expected, got nil)}), every other error its message.
     */
    static String message(ScriptError error, String function) {
        var fields = error.fields();
        return switch (error.kind()) {
            case ARGUMENT_TYPE, ARGUMENT_VALUE, ARGUMENT_RANGE -> {
                if (!(fields.get("argument") instanceof dev.averagewebdev.ccpolyglot.api.scripting.value.Int argument)) {
                    yield error.message();
                }
                var offset = fields.get("offset") instanceof dev.averagewebdev.ccpolyglot.api.scripting.value.Int o ? o.value() : 0;
                var name = fields.get("function") instanceof Text forwarded ? forwarded.value() : function;
                yield "bad argument #" + (argument.value() + offset + 1) + " to '" + shortName(name) + "' (" + detail(error) + ")";
            }
            default -> error.message();
        };
    }

    private static String shortName(String function) {
        var dot = function.lastIndexOf('.');
        return dot < 0 ? function : function.substring(dot + 1);
    }

    private static String detail(ScriptError error) {
        var fields = error.fields();
        if (error.kind() == ScriptError.Kind.ARGUMENT_TYPE && fields.get("expected") instanceof ListValue expected) {
            var names = new ArrayList<String>();
            for (var type : expected) {
                var lua = LuaValues.luaTypeName(type instanceof Text text ? text.value() : type.toString());
                if (!names.contains(lua)) names.add(lua);
            }
            var actual = fields.get("actual") instanceof Text text ? LuaValues.luaTypeName(text.value()) : "?";
            return String.join(" or ", names) + " expected, got " + actual;
        }
        if (fields.get("reason") instanceof Text reason) return reason.value();
        // The neutral message ends with the detail in brackets.
        var message = error.message();
        var open = message.indexOf('(');
        return open >= 0 && message.endsWith(")") ? message.substring(open + 1, message.length() - 1) : message;
    }
}
