// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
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
import dev.averagewebdev.ccpolyglot.core.methods.ValueArguments;
import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaString;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaUserdata;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.UnwindThrowable;
import org.squiddev.cobalt.Varargs;
import org.squiddev.cobalt.debug.DebugFrame;
import org.squiddev.cobalt.function.LibFunction;
import org.squiddev.cobalt.function.ResumableVarArgFunction;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The natives of a Lua process: an {@link dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI} as a table of
 * functions ({@link #module}), and the objects native methods return ({@link Handle}s) as tables of their methods,
 * called with a dot as in CC ({@code handle.readLine()}).
 * <p>
 * A call converts its arguments on the process's thread ({@link LuaValues}, as the JS binding does since 19.4). A
 * blocking call yields its coroutine, as in CC: the operation is the host's ({@link HostProcess#parkPromise}), and the
 * guest resumes the coroutine with a {@value #SETTLE_EVENT} event once it is done ({@link LuaGuest#settle}), so other
 * coroutines run meanwhile. Code on Cobalt's main thread (the runtime's setup) cannot yield and parks the process
 * instead. Results are CC's: one value per result, an {@link Outcome.Nothing} as {@code value, reason}
 * ({@code false, "Nothing to dig here"}, D9). A failed call raises an error object ({@link #errorObject}: kind, code,
 * message and fields) whose {@code tostring} reads as CC's message
 * ({@code bad argument #1 to 'open' (string expected, got nil)}; design question Q12 of Phase 20).
 */
final class LuaBridge {
    /** The language whose names {@code @ScriptFunction(names = …)} may override. */
    static final String LANGUAGE = "lua";
    private static final String HANDLE_KEY = "__handle";
    /** The event that resumes a coroutine waiting for a native operation: {@code id, ok, results… | error}. */
    static final String SETTLE_EVENT = "cc:settle";
    /** Where an error object keeps its text (in its hidden metatable), for messages made in Java. */
    private static final String TEXT_KEY = "__text";

    private final HostProcess process;
    private final LuaValues values;
    private final Map<String, LuaTable> modules = new HashMap<>();

    LuaBridge(HostProcess process) {
        this.process = process;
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
        var meta = new LuaTable();
        meta.rawset(HANDLE_KEY, new LuaUserdata(java));
        // getmetatable answers this instead of the table, so scripts cannot reach the Java object.
        meta.rawset("__metatable", ValueFactory.valueOf(false));
        table.setMetatable(null, meta);
        return table;
    }

    private static @Nullable Object handleTarget(LuaTable table) {
        var meta = table.getMetatable(null);
        if (meta == null) return null;
        return meta.rawget(HANDLE_KEY) instanceof LuaUserdata userdata ? userdata.userdata() : null;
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
            var call = entry.getValue();
            table.rawset(entry.getKey(), new Native(call, context));
        }
        return table;
    }

    // ── Calls ───────────────────────────────────────────────────────────────────────

    /** A native method as a Lua function that yields its coroutine while the method blocks. */
    private final class Native extends ResumableVarArgFunction<Integer> {
        private final Entry entry;
        private final IContext context;

        Native(Entry entry, IContext context) {
            this.entry = entry;
            this.context = context;
        }

        @Override
        protected Varargs invoke(LuaState state, DebugFrame frame, Varargs args) throws LuaError, UnwindThrowable {
            var onMain = state.getCurrentThread().isMainThread();
            @Nullable Object @Nullable [] values = null;
            Integer pending = null;
            process.enterHostCall();
            try {
                var result = entry.method().apply(entry.target(), context, arguments(args, entry));
                if (result.getDestination() == null) {
                    values = result.getResult();
                } else if (onMain) {
                    values = process.park(result, entry.name());
                } else {
                    pending = process.parkPromise(result);
                    frame.state = pending;
                }
            } catch (Throwable e) {
                throw failure(e, entry.name());
            } finally {
                process.leaveHostCall();
            }
            // A process that ended itself (os.exit, a signal it sent itself) does not return to its code.
            process.afterHostCall();
            if (pending == null) return results(values);
            return LuaThread.yield(state, SETTLE_FILTER);
        }

        @Override
        public Varargs resume(LuaState state, Integer operation, Varargs event) throws LuaError, UnwindThrowable {
            if (!event.first().isString() || !SETTLE_EVENT.equals(event.first().toString())
                || event.arg(2).toInteger() != operation) {
                return LuaThread.yield(state, SETTLE_FILTER);
            }
            if (event.arg(3).toBoolean()) return event.subargs(4);
            throw new LuaError(event.arg(4));
        }
    }

    private static final LuaValue SETTLE_FILTER = ValueFactory.valueOf(SETTLE_EVENT);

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
        return new ValueArguments(converted, types, null);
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
     * A native failure as Lua sees it: a table with {@code kind} ({@link ScriptError.Kind} by name), {@code code},
     * {@code message} (the native message) and the error's fields; its {@code tostring} is the CC-style message
     * ({@link #message}). The metatable is hidden.
     */
    LuaTable errorObject(ScriptError error, String function) throws LuaError {
        var object = new LuaTable();
        for (var field : error.fields().entrySet()) object.rawset(LuaValues.utf8(field.getKey()), values.toLua(field.getValue()));
        object.rawset("kind", ValueFactory.valueOf(error.kind().name()));
        if (error.code() != null) object.rawset("code", LuaValues.utf8(error.code()));
        object.rawset("message", LuaValues.utf8(error.message()));
        var text = LuaValues.utf8(message(error, function));
        var meta = new LuaTable();
        meta.rawset(TEXT_KEY, text);
        meta.rawset("__tostring", LibFunction.create((state, self) -> text));
        meta.rawset("__metatable", ValueFactory.valueOf(false));
        object.setMetatable(null, meta);
        return object;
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

    /** The event that resumes the coroutine waiting for {@code operation}: {@code cc:settle, id, ok, results… | error}. */
    Varargs settled(int operation, @Nullable ScriptException error, @Nullable Object @Nullable [] results, String function) throws LuaError {
        var id = ValueFactory.valueOf(operation);
        if (error != null) {
            return ValueFactory.varargsOf(SETTLE_FILTER, id, Constants.FALSE, errorObject(error.getError(), function));
        }
        return ValueFactory.varargsOf(SETTLE_FILTER, id, ValueFactory.varargsOf(Constants.TRUE, results(results)));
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
