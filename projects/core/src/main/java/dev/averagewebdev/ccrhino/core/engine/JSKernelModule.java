// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.kernel.KernelProcess;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import dev.averagewebdev.ccrhino.core.util.Nullability;
import org.jspecify.annotations.Nullable;
import org.mozilla.javascript.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The native module {@code internal/kernel} on Rhino (Phase 18.1): the {@link Kernel}'s process model for ROM library
 * code. It never blocks; the calling process is the pid of the calling thread ({@link EventLoop#currentPid}),
 * never an argument. Every program can require it (Phase 18.3 dropped #78), so what changes a process checks the
 * caller's rights in the kernel: its own process and its descendants, its session's TTY, and the root's hooks. The types are hand-written in {@code src/ts/types/kernel.d.ts}.
 */
final class JSKernelModule {
    static final String MODULE = "internal/kernel";

    /** Binds the ROM's signal dispatcher to its arguments as an interpreted function (see {@link RhinoProcess}). */
    private static final String BIND_JS = """
        (function (dispatch, pid, name, number) {
            return function () { dispatch(pid, name, number); };
        })
        """;

    private final Kernel kernel;
    private final EventLoop loop;
    private final Scriptable scope;
    private final Map<Integer, RhinoProcess> runtimes = new HashMap<>();
    private @Nullable Callable dispatcher;
    private @Nullable Function bind;

    private JSKernelModule(Kernel kernel, EventLoop loop, Scriptable scope) {
        this.kernel = kernel;
        this.loop = loop;
        this.scope = scope;
    }

    @FunctionalInterface
    private interface Body {
        Object call(Context cx, Object[] args);
    }

    @SuppressWarnings("serial") // never serialized
    private static final class NativeFunction extends BaseFunction {
        private static final long serialVersionUID = 1L;

        private final String name;
        private final Body body;

        NativeFunction(String name, Body body) {
            this.name = name;
            this.body = body;
        }

        @Override
        public String getFunctionName() {
            return name;
        }

        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            return body.call(cx, args);
        }
    }

    static Scriptable build(Context cx, Scriptable scope, EventLoop loop, Kernel kernel) {
        return new JSKernelModule(kernel, loop, scope).create(cx);
    }

    private @Nullable Callable handler(Context cx, int pid, Signal signal) {
        var dispatch = dispatcher;
        if (dispatch == null) return null;
        var bind = this.bind;
        if (bind == null) this.bind = bind = (Function) cx.evaluateString(scope, BIND_JS, "kernel-signal.js", 1, null);
        return (Callable) bind.call(cx, scope, scope, new Object[]{ dispatch, pid, signal.name(), signal.number() });
    }

    private Scriptable create(Context cx) {
        var module = cx.newObject(scope);

        put(cx, module, "spawn", (c, args) -> {
            var options = args.length > 0 && args[0] instanceof Scriptable o ? o : null;
            if (options == null) throw ScriptRuntime.typeError("bad argument #1 (object expected)");
            var session = ScriptableObject.getProperty(options, "session");
            var newSession = session instanceof Scriptable;
            Integer tty = null;
            if (session instanceof Scriptable s) {
                var value = ScriptableObject.getProperty(s, "tty");
                if (value instanceof Number n) tty = n.intValue();
            }
            var pgidValue = ScriptableObject.getProperty(options, "pgid");
            var background = ScriptableObject.getProperty(options, "background");
            var request = new Kernel.Spawn(
                strings(c, ScriptableObject.getProperty(options, "argv")),
                ScriptRuntime.toString(ScriptableObject.getProperty(options, "cwd")),
                newSession, tty,
                ScriptRuntime.toBoolean(orUndefined(ScriptableObject.getProperty(options, "group"))),
                pgidValue instanceof Number n ? n.intValue() : null,
                background instanceof Boolean b ? b : null
            );
            return info(c, Nullability.assertNonNull(kernel.lookup(kernel.spawn(loop.currentPid(), request))));
        });
        put(cx, module, "start", (c, args) -> kernel.start(controlled(c, "start", integer(args, 0))));
        put(cx, module, "self", (c, args) -> loop.currentPid());
        put(cx, module, "attach", (c, args) -> {
            var pid = controlled(c, "attach", integer(args, 0));
            var process = kernel.process(pid);
            if (process == null || pid == Kernel.ROOT) return Undefined.instance;
            loop.currentThread().pid = pid;
            var runtime = runtimes.computeIfAbsent(pid, p -> new RhinoProcess(loop, scope, p, this::handler));
            var pending = kernel.attach(pid, runtime);
            if (pending != null) throw new JavaScriptException(RhinoProcess.signalError(c, scope, pending), null, 0);
            return Undefined.instance;
        });
        put(cx, module, "exiting", (c, args) -> {
            var pid = controlled(c, "exiting", integer(args, 0));
            if (kernel.process(pid) == null || pid == Kernel.ROOT) return Undefined.instance;
            kernel.exiting(pid);
            loop.currentThread().pid = pid;
            return Undefined.instance;
        });
        put(cx, module, "exit", (c, args) -> {
            var pid = controlled(c, "exit", integer(args, 0));
            runtimes.remove(pid);
            return kernel.exit(pid);
        });
        put(cx, module, "info", (c, args) -> {
            var process = kernel.process(integer(args, 0));
            return process == null ? Undefined.instance : info(c, process);
        });
        put(cx, module, "list", (c, args) -> {
            var infos = new ArrayList<Object>();
            for (var process : kernel.processes()) infos.add(info(c, process));
            return c.newArray(scope, infos.toArray());
        });
        put(cx, module, "pids", (c, args) -> {
            var pids = new ArrayList<Object>();
            for (var process : kernel.processes()) pids.add(process.pid());
            return c.newArray(scope, pids.toArray());
        });
        put(cx, module, "pgid", (c, args) -> {
            var process = kernel.lookup(integer(args, 0));
            return process == null ? Undefined.instance : process.pgid();
        });
        put(cx, module, "isStopped", (c, args) -> {
            var process = kernel.process(integer(args, 0));
            return process != null && process.stopped();
        });
        put(cx, module, "isBackground", (c, args) -> {
            var process = kernel.lookup(integer(args, 0));
            return process == null ? Undefined.instance : (Object) process.background();
        });
        put(cx, module, "setCwd", (c, args) -> {
            kernel.setCwd(controlled(c, "setCwd", integer(args, 0)), ScriptRuntime.toString(arg(args, 1)));
            return Undefined.instance;
        });
        put(cx, module, "setArgv", (c, args) -> {
            kernel.setArgv(controlled(c, "setArgv", integer(args, 0)), strings(c, arg(args, 1)));
            return Undefined.instance;
        });
        put(cx, module, "setService", (c, args) -> {
            var name = arg(args, 1);
            kernel.setService(controlled(c, "setService", integer(args, 0)), name == Undefined.instance || name == null ? null : ScriptRuntime.toString(name));
            return Undefined.instance;
        });
        put(cx, module, "setBackground", (c, args) -> {
            kernel.setBackground(controlled(c, "setBackground", integer(args, 0)), ScriptRuntime.toBoolean(arg(args, 1)));
            return Undefined.instance;
        });
        put(cx, module, "catchSignal", (c, args) -> {
            kernel.catchSignal(controlled(c, "catchSignal", integer(args, 0)), signal(arg(args, 1)), ScriptRuntime.toBoolean(arg(args, 2)));
            return Undefined.instance;
        });
        put(cx, module, "kill", (c, args) -> kernel.kill(integer(args, 0), signal(arg(args, 1))));
        put(cx, module, "killGroup", (c, args) -> kernel.killGroup(loop.currentPid(), integer(args, 0), signal(arg(args, 1))));
        put(cx, module, "foreground", (c, args) -> {
            var pgid = kernel.foreground(integer(args, 0));
            return pgid == null ? Undefined.instance : pgid;
        });
        put(cx, module, "setForeground", (c, args) -> {
            var tty = integer(args, 0);
            var pgid = integer(args, 1);
            if (!kernel.mayControlTty(loop.currentPid(), tty, pgid)) throw denied(c, "setForeground", "TTY " + tty);
            kernel.setForeground(tty, pgid);
            return Undefined.instance;
        });
        put(cx, module, "inUse", (c, args) -> kernel.inUse(integer(args, 0)));
        put(cx, module, "acceptsInput", (c, args) -> kernel.acceptsInput(integer(args, 0), integer(args, 1)));
        put(cx, module, "handleSignals", (c, args) -> {
            rootOnly(c, "handleSignals");
            kernel.handleSignals();
            return Undefined.instance;
        });
        put(cx, module, "endBoot", (c, args) -> {
            rootOnly(c, "endBoot");
            kernel.endBoot();
            return Undefined.instance;
        });
        put(cx, module, "onSignal", (c, args) -> {
            rootOnly(c, "onSignal");
            dispatcher = function(args, 0);
            return Undefined.instance;
        });
        put(cx, module, "onStateChange", (c, args) -> {
            rootOnly(c, "onStateChange");
            var listener = function(args, 0);
            kernel.onStateChange(listener == null ? null : pid -> {
                var current = Context.getCurrentContext();
                listener.call(current, scope, scope, new Object[]{ pid });
            });
            return Undefined.instance;
        });
        put(cx, module, "setCloner", (c, args) -> {
            rootOnly(c, "setCloner");
            loop.setCloner(function(args, 0));
            return Undefined.instance;
        });
        put(cx, module, "engine", (c, args) -> "rhino");
        put(cx, module, "catches", (c, args) -> {
            var process = kernel.process(integer(args, 0));
            return process != null && process.catches(signal(arg(args, 1)));
        });
        put(cx, module, "signals", (c, args) -> {
            var signals = new ArrayList<Object>();
            for (var signal : Signal.values()) {
                var entry = c.newObject(scope);
                ScriptableObject.putProperty(entry, "name", signal.name());
                ScriptableObject.putProperty(entry, "number", signal.number());
                ScriptableObject.putProperty(entry, "message", signal.message());
                ScriptableObject.putProperty(entry, "catchable", signal.catchable());
                signals.add(entry);
            }
            return c.newArray(scope, signals.toArray());
        });
        put(cx, module, "signalOf", (c, args) -> {
            if (!(arg(args, 0) instanceof ScriptableObject error)) return Undefined.instance;
            if (!error.has(RhinoProcess.SIGNAL_PROPERTY, error)) return Undefined.instance;
            return error.get(RhinoProcess.SIGNAL_PROPERTY, error);
        });
        return module;
    }

    /** {@code pid}, if the calling process may change it ({@link Kernel#mayControl}); EPERM otherwise. */
    private int controlled(Context cx, String operation, int pid) {
        if (!kernel.mayControl(loop.currentPid(), pid)) throw denied(cx, operation, "process " + pid);
        return pid;
    }

    /** Hooks of the OS (the root process, at boot). */
    private void rootOnly(Context cx, String operation) {
        if (loop.currentPid() != Kernel.ROOT) throw denied(cx, operation, "the kernel");
    }

    private JavaScriptException denied(Context cx, String operation, String target) {
        return eperm(cx, scope, "internal/kernel." + operation + ": not permitted on " + target);
    }

    /** A Node-style {@code EPERM} error. */
    static JavaScriptException eperm(Context cx, Scriptable scope, String message) {
        var error = cx.newObject(scope, "Error", new Object[]{ "EPERM: operation not permitted, " + message });
        ScriptableObject.putProperty(error, "code", "EPERM");
        return new JavaScriptException(error, null, 0);
    }

    /** A frozen {@code ProcessInfo} (types/system.d.ts): {@code service} only when the process is one. */
    private Scriptable info(Context cx, KernelProcess process) {
        var info = process.info();
        var argv = cx.newArray(scope, info.argv().toArray());
        freeze(cx, argv);
        var object = cx.newObject(scope);
        ScriptableObject.putProperty(object, "pid", info.pid());
        ScriptableObject.putProperty(object, "ppid", info.ppid());
        ScriptableObject.putProperty(object, "pgid", info.pgid());
        ScriptableObject.putProperty(object, "sid", info.sid());
        ScriptableObject.putProperty(object, "argv", argv);
        ScriptableObject.putProperty(object, "cwd", info.cwd());
        ScriptableObject.putProperty(object, "tty", info.tty() == null ? null : (Object) info.tty());
        ScriptableObject.putProperty(object, "startTime", (double) info.startTime());
        ScriptableObject.putProperty(object, "state", info.state());
        if (info.service() != null) ScriptableObject.putProperty(object, "service", info.service());
        freeze(cx, object);
        return object;
    }

    private void freeze(Context cx, Scriptable object) {
        var freeze = (Callable) ScriptableObject.getProperty((Scriptable) ScriptableObject.getProperty(scope, "Object"), "freeze");
        freeze.call(cx, scope, scope, new Object[]{ object });
    }

    private void put(Context cx, Scriptable module, String name, Body body) {
        var fn = new NativeFunction(name, body);
        ScriptRuntime.setFunctionProtoAndParent(fn, cx, scope);
        ScriptableObject.putProperty(module, name, fn);
    }

    private static Object arg(Object[] args, int index) {
        return index < args.length ? args[index] : Undefined.instance;
    }

    private static Object orUndefined(@Nullable Object value) {
        return value == null || value == Scriptable.NOT_FOUND ? Undefined.instance : value;
    }

    private static int integer(Object[] args, int index) {
        var value = ScriptRuntime.toNumber(arg(args, index));
        return Double.isNaN(value) ? 0 : (int) value;
    }

    private static @Nullable Callable function(Object[] args, int index) {
        return arg(args, index) instanceof Callable fn ? fn : null;
    }

    private static List<String> strings(Context cx, Object value) {
        if (!(value instanceof Scriptable array)) return List.of();
        var result = new ArrayList<String>();
        for (var element : cx.getElements(array)) result.add(ScriptRuntime.toString(element));
        return result;
    }

    /** A signal given by its number or Node's name; anything else is a TypeError. */
    private static Signal signal(Object value) {
        Signal signal = null;
        if (value instanceof Number n && n.doubleValue() == n.intValue()) {
            signal = Signal.ofNumber(n.intValue());
        } else if (value instanceof CharSequence name) {
            signal = Signal.ofName(name.toString());
        }
        if (signal == null) throw ScriptRuntime.typeError("Unknown signal: " + ScriptRuntime.toString(value));
        return signal;
    }
}
