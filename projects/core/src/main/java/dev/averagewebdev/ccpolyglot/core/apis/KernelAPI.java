// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.Cloned;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ObjectArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.ChildStatus;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.KernelProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Message;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.util.ScriptUtil;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@code internal/kernel}: the kernel's process model for the process calling it ({@link Kernel#caller()}), plus what
 * a process needs to run children of its own: {@code start(pid, { program, env, data })} runs a created process,
 * {@code reap} / {@code waitChild} report its children's state changes, {@code send} / {@code receive} pass messages
 * between processes, {@code startData} is what its parent gave it.
 * <p>
 * Made by the {@link HostMachine} for itself; its types are hand-written ({@code types/kernel.d.ts}), so it is no
 * {@code @cc.module}.
 */
public final class KernelAPI implements IComputerAPI {
    public static final String NAME = "internal/kernel";
    private static final Logger LOG = LoggerFactory.getLogger(KernelAPI.class);
    private static final List<ScriptValue.Type> SIGNAL_TYPES = List.of(ScriptValue.Type.NUMBER, ScriptValue.Type.STRING);

    private final HostMachine machine;
    private final Kernel kernel;

    public KernelAPI(HostMachine machine) {
        this.machine = machine;
        kernel = machine.kernel();
    }

    @Override
    public String[] getNames() {
        return new String[]{ NAME };
    }

    /**
     * {@code spawn}'s options. With a {@code program} the process is created and started ({@code session} and
     * {@code group} are then flags); without, it is only created ({@code session} is {@code { tty }}).
     *
     * @param program    The module the process runs.
     * @param argv       The command line (default: the program).
     * @param cwd        The working directory (default: the caller's).
     * @param env        The environment (default: the caller's).
     * @param session    A new session: {@code true}, or {@code { tty }} without a program.
     * @param group      A process group of its own.
     * @param pgid       The process group to join.
     * @param background Whether it runs in the background (default: as the caller).
     * @param stdout     {@code 'inherit'}, {@code 'ignore'} or a native stream.
     * @param stderr     {@code 'inherit'}, {@code 'ignore'} or a native stream.
     */
    public record SpawnOptions(
        @Nullable String program, @Nullable List<?> argv, @Nullable String cwd, @Nullable Map<?, ?> env,
        @Nullable Object session, @Nullable Boolean group, @Nullable Integer pgid, @Nullable Boolean background,
        @Nullable Object stdout, @Nullable Object stderr
    ) {
    }

    /** {@code start}'s options, but {@code data}, which is read as it was cloned. */
    private record StartOptions(String program, @Nullable Map<?, ?> env, @Nullable Object stdout, @Nullable Object stderr) {
    }

    /**
     * Create a process as a child of the caller: its {@code ProcessInfo}. With a {@code program} it is started too and
     * the result is its pid.
     */
    @ScriptFunction
    public Object spawn(SpawnOptions options) throws ScriptException {
        var parent = machine.caller();
        var cwd = options.cwd() == null ? parent.cwd() : options.cwd();
        var pgid = options.pgid();
        if (options.program() == null) {
            var argv = strings(options.argv());
            Integer tty = null;
            var newSession = options.session() instanceof Map<?, ?> session;
            if (options.session() instanceof Map<?, ?> session && session.get("tty") instanceof Number number) tty = number.intValue();
            return machine.create(parent, new Kernel.Spawn(argv, cwd, newSession, tty, Boolean.TRUE.equals(options.group()), pgid, options.background()));
        }

        var program = options.program();
        var argv = options.argv() == null ? List.of(program) : strings(options.argv());
        var environment = environment(options.env(), parent.environment());
        var out = stream(options.stdout(), "stdout", parent.out());
        var err = stream(options.stderr(), "stderr", parent.err());
        return machine.spawn(parent, program, argv, cwd, environment, Boolean.TRUE.equals(options.session()),
            Boolean.TRUE.equals(options.group()), pgid, out, err);
    }

    /**
     * Run the created process {@code pid}: {@code { program, env?, data?, stdout?, stderr? }}. {@code data} may hold
     * native handles (a TTY, a pipe), which reach the child as its own objects.
     */
    @ScriptFunction
    public boolean start(int pid, @Cloned ScriptValue options) throws ScriptException {
        var at = ArgumentError.Position.of(1, "options");
        if (!(options instanceof MapValue map)) throw ArgumentError.type(at, List.of(ScriptValue.Type.MAP), options.type());
        var start = ScriptUtil.toRecord((Map<?, ?>) map.toJava(), StartOptions.class, at);
        var caller = machine.caller();
        var environment = environment(start.env(), caller.environment());
        var out = stream(start.stdout(), "stdout", caller.out());
        var err = stream(start.stderr(), "stderr", caller.err());
        machine.start(caller, pid, start.program(), environment, map.getOrAbsent("data"), out, err);
        return true;
    }

    /** A process that was created and never started (a failed start) has ended: the TTY it released, or -1. */
    @ScriptFunction
    public int exit(int pid) throws ScriptException {
        controlled("exit", pid);
        // A running process ends by itself.
        if (kernel.process(pid) != null) return -1;
        return kernel.exit(pid);
    }

    @ScriptFunction
    public MethodResult waitpid(int pid) throws ScriptException {
        return machine.waitpid(machine.caller(), pid);
    }

    @ScriptFunction
    public List<ChildStatus> reap() {
        return machine.reap(machine.caller());
    }

    @ScriptFunction
    public MethodResult waitChild(Optional<List<?>> pipes) {
        var ids = new HashSet<Integer>();
        for (var value : pipes.orElse(List.of())) if (value instanceof Number number) ids.add(number.intValue());
        return machine.waitChild(machine.caller(), Set.copyOf(ids));
    }

    @ScriptFunction
    public void send(int pid, @Cloned ScriptValue data) throws ScriptException {
        machine.send(machine.caller(), pid, data);
    }

    @ScriptFunction
    public MethodResult receive() {
        return machine.receive(machine.caller());
    }

    @ScriptFunction
    public @Nullable Message tryReceive() {
        return machine.tryReceive(machine.caller());
    }

    @ScriptFunction
    public ScriptValue startData() {
        return machine.caller().data();
    }

    @ScriptFunction
    public boolean kill(int pid, ScriptValue signal) throws ScriptException {
        return kernel.kill(pid, signal(signal, 1));
    }

    @ScriptFunction
    public boolean terminate(int pid, @Range(min = 0) double graceMs) throws ScriptException {
        controlled("terminate", pid);
        return kernel.terminate(pid, (long) (graceMs * 1_000_000));
    }

    @ScriptFunction
    public boolean killGroup(int pgid, ScriptValue signal) throws ScriptException {
        return kernel.killGroup(kernel.caller(), pgid, signal(signal, 1));
    }

    /** A process's {@code ProcessInfo} (the caller's without a pid), or nothing. */
    @ScriptFunction
    public Optional<Map<String, @Nullable Object>> info(Optional<Integer> pid) {
        var caller = kernel.caller();
        var id = pid.orElse(caller);
        var found = id == caller ? kernel.lookup(id) : kernel.process(id);
        return Optional.ofNullable(found).map(KernelAPI::info);
    }

    @ScriptFunction
    public List<Map<String, @Nullable Object>> list() {
        return kernel.processes().stream().map(KernelAPI::info).toList();
    }

    @ScriptFunction
    public List<Integer> pids() {
        return kernel.processes().stream().map(KernelProcess::pid).toList();
    }

    @ScriptFunction
    public int pid() {
        return kernel.caller();
    }

    @ScriptFunction
    public int self() {
        return kernel.caller();
    }

    @ScriptFunction
    public Optional<Integer> pgid(int pid) {
        return Optional.ofNullable(kernel.lookup(pid)).map(KernelProcess::pgid);
    }

    @ScriptFunction
    public boolean isStopped(int pid) {
        var found = kernel.process(pid);
        return found != null && found.stopped();
    }

    @ScriptFunction
    public Optional<Boolean> isBackground(int pid) {
        return Optional.ofNullable(kernel.lookup(pid)).map(KernelProcess::background);
    }

    @ScriptFunction
    public void setCwd(int pid, String cwd) throws ScriptException {
        kernel.setCwd(controlled("setCwd", pid), cwd);
    }

    @ScriptFunction
    public void setArgv(int pid, List<?> argv) throws ScriptException {
        kernel.setArgv(controlled("setArgv", pid), strings(argv));
    }

    @ScriptFunction
    public void setService(int pid, Optional<String> name) throws ScriptException {
        kernel.setService(controlled("setService", pid), name.orElse(null));
    }

    @ScriptFunction
    public void setBackground(int pid, boolean background) throws ScriptException {
        kernel.setBackground(controlled("setBackground", pid), background);
    }

    @ScriptFunction
    public void catchSignal(int pid, ScriptValue signal, boolean caught) throws ScriptException {
        kernel.catchSignal(controlled("catchSignal", pid), signal(signal, 1), caught);
    }

    @ScriptFunction
    public boolean catches(int pid, ScriptValue signal) throws ScriptException {
        var found = kernel.process(pid);
        return found != null && found.catches(signal(signal, 1));
    }

    @ScriptFunction
    public Optional<Integer> foreground(int tty) {
        return Optional.ofNullable(kernel.foreground(tty));
    }

    @ScriptFunction
    public void setForeground(int tty, int pgid) throws ScriptException {
        if (!kernel.mayControlTty(kernel.caller(), tty, pgid)) throw denied("setForeground", "TTY " + tty);
        kernel.setForeground(tty, pgid);
    }

    @ScriptFunction
    public boolean inUse(int tty) {
        return kernel.inUse(tty);
    }

    @ScriptFunction
    public boolean acceptsInput(int tty, int pid) {
        return kernel.acceptsInput(tty, pid);
    }

    /** A hook of the OS (the root's): every program can require {@code internal/kernel}. */
    @ScriptFunction
    public void handleSignals() throws ScriptException {
        if (kernel.caller() != Kernel.ROOT) throw denied("handleSignals", "the kernel");
        kernel.handleSignals();
    }

    @ScriptFunction
    public void endBoot() throws ScriptException {
        if (kernel.caller() != Kernel.ROOT) throw denied("endBoot", "the kernel");
        kernel.endBoot();
    }

    /** One entry of {@link #signals()}. */
    public record SignalInfo(String name, int number, String message, boolean catchable) {
    }

    @ScriptFunction
    public List<SignalInfo> signals() {
        var signals = new ArrayList<SignalInfo>();
        for (var signal : Signal.values()) signals.add(new SignalInfo(signal.name(), signal.number(), signal.message(), signal.catchable()));
        return signals;
    }

    /** Send the caller's standard output and error to a native stream (with a {@code write} method). */
    @ScriptFunction
    public void setOutput(ScriptValue stream) throws ScriptException {
        var sink = stream instanceof Handle handle ? sink(handle.target(), null) : null;
        if (sink == null) throw new ScriptException("setOutput: expected a native stream with write()");
        var process = machine.caller();
        process.setOutput(sink);
        if (process.isRoot()) machine.setRootOutput(sink);
    }

    private static ScriptException denied(String operation, String what) {
        return ScriptError.of(ScriptError.Kind.PERMISSION, "EPERM", "EPERM: operation not permitted, " + NAME + "." + operation + " (" + what + ")").exception();
    }

    private int controlled(String operation, int pid) throws ScriptException {
        if (!kernel.mayControl(kernel.caller(), pid)) throw denied(operation, "process " + pid);
        return pid;
    }

    /** A signal by number or Node's name; SIGTERM when not given. */
    private static Signal signal(ScriptValue value, int argument) throws ScriptException {
        Signal signal;
        switch (value) {
            case Absent ignored -> {
                return Signal.SIGTERM;
            }
            case Int(var number) -> signal = Signal.ofNumber((int) number);
            case Float(var number) -> signal = Signal.ofNumber((int) number);
            case Text(var name) -> signal = Signal.ofName(name);
            default -> throw ArgumentError.type(ArgumentError.Position.of(argument, "signal"), SIGNAL_TYPES, value.type());
        }
        if (signal == null) {
            var shown = value instanceof Text(var name) ? name : String.valueOf(value.toJava());
            throw ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "ERR_UNKNOWN_SIGNAL", "Unknown signal: " + shown).exception();
        }
        return signal;
    }

    private static List<String> strings(@Nullable List<?> values) {
        var out = new ArrayList<String>();
        if (values == null) return out;
        for (var item : values) {
            if (item == null) break;
            out.add(String.valueOf(item));
        }
        return out;
    }

    private static Map<String, String> environment(@Nullable Map<?, ?> env, Map<String, String> fallback) {
        if (env == null) return fallback;
        var copy = new HashMap<String, String>();
        for (var entry : env.entrySet()) copy.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
        return copy;
    }

    private HostProcess.Sink stream(@Nullable Object value, String key, HostProcess.Sink inherit) throws ScriptException {
        if (value == null) return inherit;
        if (value instanceof String text) {
            switch (text) {
                case "inherit" -> {
                    return inherit;
                }
                case "ignore" -> {
                    return HostProcess.Sink.NONE;
                }
                default -> {
                }
            }
        } else {
            var sink = sink(value, key);
            if (sink != null) return sink;
        }
        throw new ScriptException("spawn: options." + key + " must be 'inherit', 'ignore' or a stream");
    }

    /** A sink writing to a native stream (a Java object with a {@code write} script method), or {@code null}. */
    private HostProcess.@Nullable Sink sink(Object target, @Nullable String key) {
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
