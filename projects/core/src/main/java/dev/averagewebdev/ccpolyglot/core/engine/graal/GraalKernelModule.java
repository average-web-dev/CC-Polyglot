// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ObjectArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.KernelProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.graalvm.polyglot.Value;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code internal/kernel} on GraalJS: the kernel's process model for the process calling it, plus what a process of its own context
 * needs (Phase 18.5): {@code start(pid, { program, env, data })} runs a created process, {@code reap} /
 * {@code waitChild} report its children's state changes, {@code send} / {@code receive} pass messages between
 * processes, {@code startData} is what its parent gave it. Also in {@code internal/kernel/promises}.
 * <p>
 * {@code spawn({ program, … })} creates and starts in one step; without {@code program} it only creates.
 */
final class GraalKernelModule {
    private static final Logger LOG = LoggerFactory.getLogger(GraalKernelModule.class);

    private GraalKernelModule() {
    }

    static Map<String, ApiMethod> build(HostMachine machine, HostProcess process) {
        var kernel = machine.kernel();
        var methods = new LinkedHashMap<String, ApiMethod>();
        methods.put("spawn", (target, context, args) -> {
            if (args.get(0) instanceof Map<?, ?> options && options.get("program") != null) {
                return MethodResult.of(spawn(machine, process, args));
            }
            return MethodResult.of(create(machine, process, args));
        });
        methods.put("start", (target, context, args) -> {
            start(machine, process, args);
            return MethodResult.of(true);
        });
        methods.put("exit", (target, context, args) -> {
            // Only a process that was created and never started (a failed start): a running one ends by itself.
            var pid = controlled(kernel, process, "exit", args.getInt(0));
            if (kernel.process(pid) != null) return MethodResult.of(-1);
            return MethodResult.of(kernel.exit(pid));
        });
        methods.put("waitpid", (target, context, args) -> machine.waitpid(process, args.getInt(0)));
        methods.put("reap", (target, context, args) -> MethodResult.of(machine.reap(process)));
        methods.put("waitChild", (target, context, args) -> {
            var pipes = new HashSet<Integer>();
            if (args.get(0) instanceof List<?> list) {
                for (var value : list) if (value instanceof Number number) pipes.add(number.intValue());
            }
            return machine.waitChild(process, Set.copyOf(pipes));
        });
        methods.put("send", (target, context, args) -> {
            var raw = ((GraalBridge.GraalArguments) args).raw(1);
            var bridge = bridge(process);
            machine.send(process, args.getInt(0), bridge.values.toValue(raw, GraalValues.Mode.CLONE));
            return MethodResult.of();
        });
        methods.put("receive", (target, context, args) -> machine.receive(process));
        methods.put("tryReceive", (target, context, args) -> MethodResult.of(machine.tryReceive(process)));
        methods.put("startData", (target, context, args) -> MethodResult.of(process.data()));
        methods.put("kill", (target, context, args) -> MethodResult.of(kernel.kill(args.getInt(0), signal(args, 1))));
        methods.put("terminate", (target, context, args) -> {
            var pid = controlled(kernel, process, "terminate", args.getInt(0));
            var graceMillis = args.getFiniteDouble(1);
            if (graceMillis < 0) throw new ScriptException("grace must not be negative");
            return MethodResult.of(kernel.terminate(pid, (long) (graceMillis * 1_000_000)));
        });
        methods.put("killGroup", (target, context, args) -> MethodResult.of(kernel.killGroup(process.pid, args.getInt(0), signal(args, 1))));
        methods.put("info", (target, context, args) -> {
            var pid = args.count() == 0 || args.get(0) == null ? process.pid : args.getInt(0);
            var found = pid == process.pid ? kernel.lookup(pid) : kernel.process(pid);
            return found == null ? MethodResult.of() : MethodResult.of(info(found));
        });
        methods.put("list", (target, context, args) -> MethodResult.of(kernel.processes().stream().map(GraalKernelModule::info).toList()));
        methods.put("pids", (target, context, args) -> MethodResult.of(kernel.processes().stream().map(p -> (long) p.pid()).toList()));
        methods.put("pid", (target, context, args) -> MethodResult.of(process.pid));
        methods.put("self", (target, context, args) -> MethodResult.of(process.pid));
        methods.put("pgid", (target, context, args) -> {
            var found = kernel.lookup(args.getInt(0));
            return found == null ? MethodResult.of() : MethodResult.of(found.pgid());
        });
        methods.put("isStopped", (target, context, args) -> {
            var found = kernel.process(args.getInt(0));
            return MethodResult.of(found != null && found.stopped());
        });
        methods.put("isBackground", (target, context, args) -> {
            var found = kernel.lookup(args.getInt(0));
            return found == null ? MethodResult.of() : MethodResult.of(found.background());
        });
        methods.put("setCwd", (target, context, args) -> {
            kernel.setCwd(controlled(kernel, process, "setCwd", args.getInt(0)), args.getString(1));
            return MethodResult.of();
        });
        methods.put("setArgv", (target, context, args) -> {
            kernel.setArgv(controlled(kernel, process, "setArgv", args.getInt(0)), strings(args.get(1)));
            return MethodResult.of();
        });
        methods.put("setService", (target, context, args) -> {
            var name = args.get(1);
            kernel.setService(controlled(kernel, process, "setService", args.getInt(0)), name == null ? null : name.toString());
            return MethodResult.of();
        });
        methods.put("setBackground", (target, context, args) -> {
            kernel.setBackground(controlled(kernel, process, "setBackground", args.getInt(0)), Boolean.TRUE.equals(args.get(1)));
            return MethodResult.of();
        });
        methods.put("catchSignal", (target, context, args) -> {
            kernel.catchSignal(controlled(kernel, process, "catchSignal", args.getInt(0)), signal(args, 1), Boolean.TRUE.equals(args.get(2)));
            return MethodResult.of();
        });
        methods.put("catches", (target, context, args) -> {
            var found = kernel.process(args.getInt(0));
            return MethodResult.of(found != null && found.catches(signal(args, 1)));
        });
        methods.put("foreground", (target, context, args) -> {
            var pgid = kernel.foreground(args.getInt(0));
            return pgid == null ? MethodResult.of() : MethodResult.of(pgid);
        });
        methods.put("setForeground", (target, context, args) -> {
            var tty = args.getInt(0);
            var pgid = args.getInt(1);
            if (!kernel.mayControlTty(process.pid, tty, pgid)) throw denied("setForeground", "TTY " + tty);
            kernel.setForeground(tty, pgid);
            return MethodResult.of();
        });
        methods.put("inUse", (target, context, args) -> MethodResult.of(kernel.inUse(args.getInt(0))));
        methods.put("acceptsInput", (target, context, args) -> MethodResult.of(kernel.acceptsInput(args.getInt(0), args.getInt(1))));
        methods.put("handleSignals", (target, context, args) -> {
            // A hook of the OS: every program can require internal/kernel (#78 was dropped in Phase 18.3).
            if (!process.isRoot()) throw denied("handleSignals", "the kernel");
            kernel.handleSignals();
            return MethodResult.of();
        });
        methods.put("endBoot", (target, context, args) -> {
            if (!process.isRoot()) throw denied("endBoot", "the kernel");
            kernel.endBoot();
            return MethodResult.of();
        });
        methods.put("signals", (target, context, args) -> {
            var signals = new ArrayList<Map<String, Object>>();
            for (var signal : Signal.values()) {
                var entry = new LinkedHashMap<String, Object>();
                entry.put("name", signal.name());
                entry.put("number", (long) signal.number());
                entry.put("message", signal.message());
                entry.put("catchable", signal.catchable());
                signals.add(entry);
            }
            return MethodResult.of(signals);
        });
        methods.put("setOutput", (target, context, args) -> {
            var sink = sink(machine, process, ((GraalBridge.GraalArguments) args).raw(0), null);
            if (sink == null) throw new ScriptException("setOutput: expected a native stream with write()");
            process.setOutput(sink);
            if (process.isRoot()) machine.setRootOutput(sink);
            return MethodResult.of();
        });
        return methods;
    }

    private static GraalBridge bridge(HostProcess process) throws ScriptException {
        var bridge = process.guest() instanceof GraalJSBinding js ? js.bridge() : null;
        if (bridge == null) throw new ScriptException("No runtime");
        return bridge;
    }

    private static ScriptException denied(String operation, String what) {
        return ScriptError.of(ScriptError.Kind.PERMISSION, "EPERM", "EPERM: operation not permitted, internal/kernel." + operation + " (" + what + ")").exception();
    }

    private static int controlled(Kernel kernel, HostProcess caller, String operation, int pid) throws ScriptException {
        if (!kernel.mayControl(caller.pid, pid)) throw denied(operation, "process " + pid);
        return pid;
    }

    private static Signal signal(IArguments args, int index) throws ScriptException {
        var value = args.get(index);
        if (value == null) return Signal.SIGTERM;
        var signal = value instanceof Number number ? Signal.ofNumber(number.intValue()) : Signal.ofName(value.toString());
        if (signal == null) throw ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "ERR_UNKNOWN_SIGNAL", "Unknown signal: " + value).exception();
        return signal;
    }

    private static List<String> strings(@Nullable Object value) {
        var out = new ArrayList<String>();
        if (value instanceof List<?> list) {
            for (var item : list) {
                if (item == null) break;
                out.add(String.valueOf(item));
            }
        }
        return out;
    }

    private static Map<String, String> environment(@Nullable Object value, Map<String, String> fallback) {
        if (!(value instanceof Map<?, ?> env)) return fallback;
        var copy = new HashMap<String, String>();
        for (var entry : env.entrySet()) copy.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
        return copy;
    }

    /** {@code spawn({ argv, cwd?, session?: { tty }, group?, pgid?, background? })} without a program: create only. */
    private static Object create(HostMachine machine, HostProcess parent, IArguments args) throws ScriptException {
        if (!(args.get(0) instanceof Map<?, ?> options)) throw new ScriptException("spawn: expected an options object");
        var argv = strings(options.get("argv"));
        var cwd = options.get("cwd") instanceof String dir ? dir : parent.cwd();
        var newSession = options.get("session") instanceof Map<?, ?>;
        Integer tty = null;
        if (options.get("session") instanceof Map<?, ?> session && session.get("tty") instanceof Number number) tty = number.intValue();
        var pgid = options.get("pgid") instanceof Number number ? Integer.valueOf(number.intValue()) : null;
        var background = options.get("background") instanceof Boolean flag ? flag : null;
        return machine.create(parent, new Kernel.Spawn(argv, cwd, newSession, tty, Boolean.TRUE.equals(options.get("group")), pgid, background));
    }

    /**
     * {@code start(pid, { program, env?, data?, stdout?, stderr? })}: run the created process {@code pid}. {@code data}
     * may hold native handles (a TTY, a pipe), which reach the child as its own objects.
     */
    private static void start(HostMachine machine, HostProcess caller, IArguments args) throws ScriptException {
        var pid = args.getInt(0);
        if (!(args.get(1) instanceof Map<?, ?> options)) throw new ScriptException("start: expected an options object");
        if (!(options.get("program") instanceof String program)) throw new ScriptException("start: options.program must be a string");
        var environment = environment(options.get("env"), caller.environment());
        var raw = ((GraalBridge.GraalArguments) args).raw(1);
        ScriptValue data = Absent.INSTANCE;
        if (raw != null && raw.hasMember("data")) data = bridge(caller).values.toValue(raw.getMember("data"), GraalValues.Mode.CLONE_WITH_HANDLES);
        var out = stream(machine, caller, raw, "stdout", caller.out());
        var err = stream(machine, caller, raw, "stderr", caller.err());
        machine.start(caller, pid, program, environment, data, out, err);
    }

    /**
     * {@code spawn({ program, argv?, cwd?, env?, session?, group?, pgid?, stdout?, stderr? })}: the pid. A stream is
     * {@code 'inherit'} (the default: the caller's), {@code 'ignore'}, or a native stream with {@code write()} (e.g. a
     * TTY's stdout).
     */
    private static int spawn(HostMachine machine, HostProcess parent, IArguments args) throws ScriptException {
        if (!(args.get(0) instanceof Map<?, ?> options)) throw new ScriptException("spawn: expected an options object");
        if (!(options.get("program") instanceof String program)) throw new ScriptException("spawn: options.program must be a string");
        var argv = new ArrayList<String>();
        if (options.get("argv") instanceof List<?>) {
            argv.addAll(strings(options.get("argv")));
        } else {
            argv.add(program);
        }
        var cwd = options.get("cwd") instanceof String dir ? dir : parent.cwd();
        var environment = environment(options.get("env"), parent.environment());
        var session = Boolean.TRUE.equals(options.get("session"));
        var group = Boolean.TRUE.equals(options.get("group"));
        var pgid = options.get("pgid") instanceof Number number ? Integer.valueOf(number.intValue()) : null;

        var raw = ((GraalBridge.GraalArguments) args).raw(0);
        var out = stream(machine, parent, raw, "stdout", parent.out());
        var err = stream(machine, parent, raw, "stderr", parent.err());
        return machine.spawn(parent, program, argv, cwd, environment, session, group, pgid, out, err);
    }

    private static HostProcess.Sink stream(
        HostMachine machine, HostProcess parent, @Nullable Value options, String key, HostProcess.Sink inherit
    ) throws ScriptException {
        var value = options == null || !options.hasMember(key) ? null : options.getMember(key);
        if (value == null || value.isNull()) return inherit;
        if (value.isString()) {
            return switch (value.asString()) {
                case "inherit" -> inherit;
                case "ignore" -> HostProcess.Sink.NONE;
                default -> throw new ScriptException("spawn: options." + key + " must be 'inherit', 'ignore' or a stream");
            };
        }
        var sink = sink(machine, parent, value, key);
        if (sink == null) throw new ScriptException("spawn: options." + key + " must be 'inherit', 'ignore' or a stream");
        return sink;
    }

    /** A sink writing to a native stream (a Java object with a {@code write} script method), or {@code null}. */
    private static HostProcess.@Nullable Sink sink(HostMachine machine, HostProcess process, @Nullable Value value, @Nullable String key) {
        var bridge = process.guest() instanceof GraalJSBinding js ? js.bridge() : null;
        var target = bridge == null ? null : bridge.handleTarget(value);
        if (target == null) return null;
        var write = new ApiMethod[1];
        var receiver = new Object[1];
        machine.methods().forEachMethod(target, (object, name, method, info) -> {
            if (name.equals("write")) {
                write[0] = method;
                receiver[0] = object;
            }
        });
        if (write[0] == null) return null;
        var method = write[0];
        var object = receiver[0];
        var context = machine.context();
        return text -> {
            try {
                // A full pipe would block: the text is dropped instead (the ROM's streams have back-pressure).
                method.apply(object, context, new ObjectArguments(List.of(text)));
            } catch (ScriptException | RuntimeException e) {
                LOG.debug("Writing to {} failed", key == null ? "the console" : key, e);
            }
        };
    }

    /** A {@code ProcessInfo} (types/system.d.ts): {@code service} only when the process is one. */
    private static Map<String, @Nullable Object> info(KernelProcess process) {
        var info = process.info();
        var object = new LinkedHashMap<String, @Nullable Object>();
        object.put("pid", info.pid());
        object.put("ppid", info.ppid());
        object.put("pgid", info.pgid());
        object.put("sid", info.sid());
        object.put("argv", info.argv());
        object.put("cwd", info.cwd());
        object.put("tty", info.tty());
        object.put("startTime", info.startTime());
        object.put("state", info.state());
        if (info.service() != null) object.put("service", info.service());
        return object;
    }
}
