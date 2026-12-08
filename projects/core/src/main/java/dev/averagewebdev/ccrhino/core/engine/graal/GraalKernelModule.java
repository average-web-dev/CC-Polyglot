// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IArguments;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ObjectArguments;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.kernel.KernelProcess;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import org.graalvm.polyglot.Value;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code internal/kernel} on GraalJS (Phase 18.2): the kernel's process model for the process calling it, plus
 * {@code spawn} (create and start a program as a process) and {@code waitpid} (park until a child ended). Also in
 * {@code internal/kernel/promises}.
 */
final class GraalKernelModule {
    private static final Logger LOG = LoggerFactory.getLogger(GraalKernelModule.class);

    private GraalKernelModule() {
    }

    static Map<String, ApiMethod> build(GraalJSMachine machine, GraalProcess process) {
        var kernel = machine.kernel();
        var methods = new LinkedHashMap<String, ApiMethod>();
        methods.put("spawn", (target, context, args) -> MethodResult.of(spawn(machine, process, args)));
        methods.put("waitpid", (target, context, args) -> machine.waitpid(process, args.getInt(0)));
        methods.put("kill", (target, context, args) -> MethodResult.of(kernel.kill(args.getInt(0), signal(args, 1))));
        methods.put("killGroup", (target, context, args) -> MethodResult.of(kernel.killGroup(process.pid, args.getInt(0), signal(args, 1))));
        methods.put("info", (target, context, args) -> {
            var pid = args.count() == 0 || args.get(0) == null ? process.pid : args.getInt(0);
            var found = kernel.lookup(pid);
            return MethodResult.of(found == null ? null : found.info());
        });
        methods.put("list", (target, context, args) -> MethodResult.of(kernel.processes().stream().map(KernelProcess::info).toList()));
        methods.put("pid", (target, context, args) -> MethodResult.of(process.pid));
        methods.put("handleSignals", (target, context, args) -> {
            // A hook of the OS: every program can require internal/kernel (#78 was dropped in Phase 18.3).
            if (!process.isRoot()) {
                throw new ScriptException("EPERM: operation not permitted, internal/kernel.handleSignals", Map.of("code", "EPERM"));
            }
            kernel.handleSignals();
            return MethodResult.of();
        });
        methods.put("setOutput", (target, context, args) -> {
            var sink = sink(machine, process, ((GraalBridge.GraalArguments) args).raw(0), null);
            if (sink == null) throw new ScriptException("setOutput: expected a native stream with write()");
            process.out = sink;
            process.err = sink;
            if (process.isRoot()) machine.setRootOutput(sink);
            return MethodResult.of();
        });
        return methods;
    }

    private static Signal signal(IArguments args, int index) throws ScriptException {
        var value = args.get(index);
        if (value == null) return Signal.SIGTERM;
        var signal = value instanceof Number number ? Signal.ofNumber(number.intValue()) : Signal.ofName(value.toString());
        if (signal == null) throw new ScriptException("Unknown signal: " + value, Map.of("code", "ERR_UNKNOWN_SIGNAL"));
        return signal;
    }

    /**
     * {@code spawn({ program, argv?, cwd?, env?, session?, group?, pgid?, stdout?, stderr? })}: the pid. A stream is
     * {@code 'inherit'} (the default: the caller's), {@code 'ignore'}, or a native stream with {@code write()} (e.g. a
     * TTY's stdout).
     */
    private static int spawn(GraalJSMachine machine, GraalProcess parent, IArguments args) throws ScriptException {
        if (!(args.get(0) instanceof Map<?, ?> options)) throw new ScriptException("spawn: expected an options object");
        if (!(options.get("program") instanceof String program)) throw new ScriptException("spawn: options.program must be a string");
        var argv = new ArrayList<String>();
        if (options.get("argv") instanceof Map<?, ?> list) {
            for (var i = 1; list.containsKey((long) i); i++) argv.add(String.valueOf(list.get((long) i)));
        } else {
            argv.add(program);
        }
        var cwd = options.get("cwd") instanceof String dir ? dir : parent.cwd();
        Map<String, String> environment = parent.environment();
        if (options.get("env") instanceof Map<?, ?> env) {
            var copy = new HashMap<String, String>();
            for (var entry : env.entrySet()) copy.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            environment = copy;
        }
        var session = Boolean.TRUE.equals(options.get("session"));
        var group = Boolean.TRUE.equals(options.get("group"));
        var pgid = options.get("pgid") instanceof Number number ? Integer.valueOf(number.intValue()) : null;

        var raw = ((GraalBridge.GraalArguments) args).raw(0);
        var out = stream(machine, parent, raw, "stdout", parent.out);
        var err = stream(machine, parent, raw, "stderr", parent.err);
        return machine.spawn(parent, program, argv, cwd, environment, session, group, pgid, out, err);
    }

    private static GraalProcess.Sink stream(
        GraalJSMachine machine, GraalProcess parent, @Nullable Value options, String key, GraalProcess.Sink inherit
    ) throws ScriptException {
        var value = options == null || !options.hasMember(key) ? null : options.getMember(key);
        if (value == null || value.isNull()) return inherit;
        if (value.isString()) {
            return switch (value.asString()) {
                case "inherit" -> inherit;
                case "ignore" -> GraalProcess.Sink.NONE;
                default -> throw new ScriptException("spawn: options." + key + " must be 'inherit', 'ignore' or a stream");
            };
        }
        var sink = sink(machine, parent, value, key);
        if (sink == null) throw new ScriptException("spawn: options." + key + " must be 'inherit', 'ignore' or a stream");
        return sink;
    }

    /** A sink writing to a native stream (a Java object with a {@code write} script method), or {@code null}. */
    private static GraalProcess.@Nullable Sink sink(GraalJSMachine machine, GraalProcess process, @Nullable Value value, @Nullable String key) {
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
                // A full pipe would block: the text is dropped instead (streams with back-pressure come with 18.5).
                method.apply(object, context, new ObjectArguments(List.of(text)));
            } catch (ScriptException | RuntimeException e) {
                LOG.debug("Writing to {} failed", key == null ? "the console" : key, e);
            }
        };
    }
}
