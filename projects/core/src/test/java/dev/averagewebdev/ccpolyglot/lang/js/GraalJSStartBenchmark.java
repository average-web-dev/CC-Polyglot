// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.lang.js.modules.ModuleSources;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.CodecAPI;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.apis.tty.TtyHandle;
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileMount;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import dev.averagewebdev.ccpolyglot.core.tty.Tty;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Phase 18.3: the start time and heap of a GraalJS process that loads ROM modules, with and without the kept ROM
 * sources ({@link ModuleSources}). Thresholds of 18.0: median start ≤ 5 ms, p95 ≤ 10 ms, ≤ 300 KiB per live process.
 * Not part of the normal run: {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*GraalJSStartBenchmark*'};
 * the numbers are in the test's standard output. Needs the transpiled ROM ({@code :core:transpileTypeScript}): GraalJS's
 * build (native ES modules) since Phase 18.4.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class GraalJSStartBenchmark {
    private static final Path ROM = Path.of("build/generated/romData/rom");
    /** ROM modules that load on GraalJS before the ROM's process model moves (18.5). */
    private static final String MODULES = "['path', 'events', 'geometry', 'color', 'util', 'os', 'config', 'term']";

    /** {@code probe.mark(what)}: a time stamp; {@code probe.gc()}: a full collection. */
    public static final class Probe implements IComputerAPI {
        final List<Long> spawned = Collections.synchronizedList(new ArrayList<>());
        final List<Long> ready = Collections.synchronizedList(new ArrayList<>());
        final List<String> notes = Collections.synchronizedList(new ArrayList<>());
        volatile boolean done;
        volatile long doneAt;

        @Override
        public String[] getNames() {
            return new String[]{ "probe" };
        }

        @ScriptFunction
        public final void mark(String what) {
            var now = System.nanoTime();
            switch (what) {
                case "spawn" -> spawned.add(now);
                case "ready" -> ready.add(now);
                case "done" -> {
                    doneAt = now;
                    done = true;
                }
                default -> notes.add(what);
            }
        }

        @ScriptFunction
        public final void gc() {
            System.gc();
        }

        @ScriptFunction
        public final void noop() {
        }
    }

    /**
     * A native module without functions: enough for ROM modules that only take a reference at load time (since 18.4 the
     * ROM is ES modules, whose imports must all resolve: without these the modules failed to load).
     */
    private static IComputerAPI empty(String name) {
        return new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[]{ name };
            }
        };
    }

    /** {@code internal/pty} as {@code internal/tty} needs it: a child without streams reads and writes empty pipes. */
    public static final class Pty implements IComputerAPI {
        @Override
        public String[] getNames() {
            return new String[]{ "internal/pty" };
        }

        @ScriptFunction
        public PipeHandle createPipe(Optional<Integer> capacity) {
            return PipeHandle.of(event -> {
            }, new Pipe());
        }
    }

    /** {@code internal/screen} as {@code internal/tty} needs it: a console is a virtual TTY. */
    public static final class Screen implements IComputerAPI {
        @Override
        public String[] getNames() {
            return new String[]{ "internal/screen" };
        }

        @ScriptFunction
        public TtyHandle getConsole(int index) {
            return new TtyHandle(event -> {
            }, new Tty(51, 19), false);
        }

        @ScriptFunction
        public void activate() {
        }
    }

    private static HostMachine boot(Probe probe, String init, String program) throws Exception {
        return boot(probe, init, program, Map.of());
    }

    private static HostMachine boot(Probe probe, String init, String program, Map<String, String> files) throws Exception {
        var timers = new MachineTimers() {
            private final AtomicInteger ids = new AtomicInteger();

            @Override
            public Started start(long ticks) {
                return new Started(ids.incrementAndGet(), Long.MAX_VALUE);
            }

            @Override
            public void cancel(int id) {
            }
        };
        var mount = new MemoryMount().addFile("prog.js", program);
        files.forEach(mount::addFile);
        var fs = new FileSystem("hdd", mount);
        // Only the libraries: without /rom/os/process.js the JS runtime starts the program itself (19.5), which is what
        // this measures; the launcher's cost is in ProgramStartBenchmark.
        fs.mountRom("rom", "rom/lib", new FileMount(ROM.resolve("lib")));
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(probe, new CodecAPI(), empty("internal/system"), empty("internal/fs"), new Pty(),
                empty("internal/parallel"), empty("internal/async"), new Screen()), ApiMethodSupplier.create(List.of()), "bench", fs, () -> {
            }, timers, kernel);
        var machine = new HostMachine(environment, ComputerBootstrap.mountInit(fs, init));
        kernel.boot(machine);
        return machine;
    }

    private static void drive(HostMachine machine, java.util.function.BooleanSupplier done) {
        var result = machine.handleEvent(null, null);
        assertFalse(result.isError(), result.getMessage());
        var deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
        while (!done.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError("Timed out");
            result = machine.handleEvent("cc:js-tick", new Object[0]);
            assertFalse(result.isError(), result.getMessage());
        }
    }

    private static final String SEQUENTIAL = """
        const kernel = require('internal/kernel');
        const kernelPromises = require('internal/kernel/promises');
        const probe = require('probe');
        (async () => {
            for (let i = 0; i < %d; i++) {
                if (%s) probe.gc();
                probe.mark('spawn');
                await kernelPromises.waitpid(kernel.spawn({ program: '/prog.js' }));
            }
            probe.mark('done');
        })();
        """;

    private static final String PROGRAM = """
        const probe = require('probe');
        for (const id of %s) {
            try { require(id); } catch (e) { probe.mark('failed ' + id + ': ' + e.message); }
        }
        probe.mark('ready');
        if (process.pid === 1) probe.mark('modules required: ' + (require.cache ? require.cache.size : 'n/a'));
        """;

    /** Whether the root process loads the program's modules first (as the OS does). */
    private static final ThreadLocal<Boolean> ROOT_HOLDS = ThreadLocal.withInitial(() -> false);

    private static String startTimes(String label, boolean keep, boolean gc, String modules, int runs) throws Exception {
        return startTimes(label, keep, false, gc, modules, runs);
    }

    private static String startTimes(String label, boolean keep, boolean unshared, boolean gc, String modules, int runs) throws Exception {
        ModuleSources.keepRom = keep;
        ModuleSources.unshared = unshared;
        try {
            var probe = new Probe();
            // The root holds the modules too, as the OS does in a computer: their parses stay in the engine's cache.
            var root = ROOT_HOLDS.get() ? "for (const id of " + modules + ") { try { require(id); } catch (e) {} }\n" : "";
            var machine = boot(probe, root + SEQUENTIAL.formatted(runs, gc), PROGRAM.formatted(modules));
            try {
                drive(machine, () -> probe.done);
            } finally {
                machine.close();
            }
            var times = new ArrayList<Double>();
            // The first 50 warm the engine up (class loading, the interpreter's profiles).
            for (var i = 50; i < runs; i++) times.add((probe.ready.get(i) - probe.spawned.get(i)) / 1e6);
            Collections.sort(times);
            return "%-44s median %6.2f ms  p95 %6.2f ms  max %6.2f ms%s".formatted(label, times.get(times.size() / 2),
                times.get((int) (times.size() * 0.95)), times.getLast(), probe.notes.isEmpty() ? "" : "  " + probe.notes.stream().distinct().toList());
        } finally {
            ModuleSources.keepRom = true;
            ModuleSources.unshared = false;
        }
    }

    // Spawns `count` live processes on every `more` event.
    private static final String LIVE = """
        const kernel = require('internal/kernel');
        require('internal/events').on('more', count => {
            for (let i = 0; i < count; i++) kernel.spawn({ program: '/prog.js' });
        });
        require('internal/loop').handle();
        """;

    private static long usedHeapAfterGc() throws InterruptedException {
        var memory = ManagementFactory.getMemoryMXBean();
        long used = Long.MAX_VALUE;
        for (var i = 0; i < 5; i++) {
            System.gc();
            Thread.sleep(200);
            used = Math.min(used, memory.getHeapMemoryUsage().getUsed());
        }
        return used;
    }

    /** The heap of {@code count} more live processes, after {@code warm} of them settled the shared state. */
    private static String heapPerProcess(String label, String modules, int warm, int count) throws Exception {
        var probe = new Probe();
        var program = PROGRAM.formatted(modules) + "setInterval(() => {}, 3600000);\n";
        var machine = boot(probe, LIVE, program);
        try {
            drive(machine, () -> true);
            machine.handleEvent("more", new Object[]{ warm });
            drive(machine, () -> probe.ready.size() >= warm);
            var before = usedHeapAfterGc();
            machine.handleEvent("more", new Object[]{ count });
            drive(machine, () -> probe.ready.size() >= warm + count);
            var after = usedHeapAfterGc();
            return "%-44s %6.0f KiB per live process (%d processes)".formatted(label, (after - before) / 1024.0 / count, count);
        } finally {
            machine.close();
        }
    }

    // Phase 18.6, for the performance guide: what crossing between processes and into the host costs.
    private static final String EMIT_RECEIVER = """
        const kernel = require('internal/kernel');
        const probe = require('probe');
        let n = 0;
        require('internal/events').on('msg', () => { if (++n === %d) probe.mark('done'); });
        if (%s) kernel.spawn({ program: '/prog.js' });
        require('internal/loop').handle();
        """;

    private static final String EMIT_SENDER = """
        const probe = require('probe');
        const events = require('internal/events');
        const payload = %s;
        probe.mark('spawn');
        for (let i = 0; i < %d; i++) events.emit('msg', payload);
        """;

    private static String emitTimes(String label, boolean otherProcess, String payload, int count) throws Exception {
        var probe = new Probe();
        var sender = EMIT_SENDER.formatted(payload, count);
        var init = EMIT_RECEIVER.formatted(count, otherProcess) + (otherProcess ? "" : "{\n" + sender + "}\n");
        var machine = boot(probe, init, sender);
        try {
            drive(machine, () -> probe.done);
        } finally {
            machine.close();
        }
        var micros = (probe.doneAt - probe.spawned.getFirst()) / 1e3 / count;
        return "%-44s %8.2f µs per event (%d events)".formatted(label, micros, count);
    }

    private static final String HOST_CALLS = """
        const probe = require('probe');
        const promises = require('probe/promises');
        const n = %d;
        (async () => {
            for (let round = 0; round < 2; round++) {
                let t = Date.now();
                for (let i = 0; i < n; i++) probe.noop();
                const sync = (Date.now() - t) * 1000 / n;
                t = Date.now();
                for (let i = 0; i < n; i++) await promises.noop();
                const awaited = (Date.now() - t) * 1000 / n;
                t = Date.now();
                await Promise.all(Array.from({ length: n }, () => promises.noop()));
                const all = (Date.now() - t) * 1000 / n;
                if (round === 1) probe.mark(`host call: sync ${sync.toFixed(2)} µs, awaited promise ${awaited.toFixed(2)} µs, Promise.all ${all.toFixed(2)} µs (per call, ${n} calls)`);
            }
            probe.mark('done');
        })();
        """;

    @Test
    void crossing_processes_and_the_host() throws Exception {
        var out = new ArrayList<String>();
        var small = "{ a: 1, b: 'two' }";
        var kib = "{ text: 'x'.repeat(1000), list: Array.from({ length: 50 }, (_, i) => i) }";
        var bytes = "new Uint8Array(65536)";
        out.add(emitTimes("emit, same process, small object", false, small, 20_000));
        out.add(emitTimes("emit, other process, small object", true, small, 20_000));
        out.add(emitTimes("emit, same process, 1 KiB object", false, kib, 5_000));
        out.add(emitTimes("emit, other process, 1 KiB object", true, kib, 5_000));
        out.add(emitTimes("emit, other process, 64 KiB Uint8Array", true, bytes, 1_000));
        var probe = new Probe();
        var machine = boot(probe, HOST_CALLS.formatted(20_000), "");
        try {
            drive(machine, () -> probe.done);
        } finally {
            machine.close();
        }
        out.addAll(probe.notes);
        System.out.println("GraalJS crossings (Phase 18.6):\n  " + String.join("\n  ", out));
    }

    /** Phase 18.6: what one ROM module (with what it imports) adds to a process's start. */
    @Test
    void start_time_per_module() throws Exception {
        assumeTrue(Files.isDirectory(ROM), "transpile the ROM first");
        var processes = CoreConfig.maxProcesses;
        CoreConfig.maxProcesses = 512;
        try {
            var out = new ArrayList<String>();
            for (var module : System.getenv().getOrDefault("CC_POLYGLOT_BENCHMARK_MODULES",
                "internal/validators,internal/errors,util,internal/csi,internal/util/mime,internal/encoding,internal/dom,timers,"
                    + "internal/util/parse_args,internal/util/command,geometry,color,events,path,process,internal/tty,internal/keys,"
                    + "internal/stream,tty,system,os,config,term,/rom/lib/internal/globals").split(",")) {
                out.add(startTimes(module, true, false, "['" + module + "']", 120));
                // The root's copy keeps nothing for the children (Phase 18.6: no difference), so only on request.
                if (System.getenv("CC_POLYGLOT_BENCHMARK_ROOT") == null) continue;
                ROOT_HOLDS.set(true);
                try {
                    out.add(startTimes(module + " (root holds it)", true, false, "['" + module + "']", 120));
                } finally {
                    ROOT_HOLDS.set(false);
                }
            }
            System.out.println("GraalJS start per module (Phase 18.6):\n  " + String.join("\n  ", out));
        } finally {
            CoreConfig.maxProcesses = processes;
        }
    }

    /**
     * A program of 4000 functions (each exported, or none): started by the runtime's import(), or required (a static
     * import) by a small one.
     */
    private static String bigProgramTimes(String label, boolean viaRequire, boolean exported, int runs) throws Exception {
        var big = new StringBuilder();
        for (var i = 0; i < 4000; i++) {
            big.append(exported ? "export " : "").append("function f").append(i).append("(a, b) { return a * ").append(i).append(" + b; }\n");
        }
        big.append("export const count = 4000;\nrequire('probe').mark('ready');\n");
        var probe = new Probe();
        var init = SEQUENTIAL.formatted(runs, false).replace("'/prog.js'", viaRequire ? "'/prog.js'" : "'/big.mjs'");
        var machine = boot(probe, init, "require('/big.mjs');\n", Map.of("big.mjs", big.toString()));
        try {
            drive(machine, () -> probe.done);
        } finally {
            machine.close();
        }
        var times = new ArrayList<Double>();
        for (var i = 20; i < runs; i++) times.add((probe.ready.get(i) - probe.spawned.get(i)) / 1e6);
        Collections.sort(times);
        return "%-44s median %6.2f ms  p95 %6.2f ms".formatted(label, times.get(times.size() / 2), times.get((int) (times.size() * 0.95)));
    }

    /** Phase 18.6: whether a program's parse is shared between processes when the runtime starts it. */
    @Test
    void big_program_start() throws Exception {
        assumeTrue(Files.isDirectory(ROM), "transpile the ROM first");
        System.out.println("GraalJS big program start (Phase 18.6):\n  " + String.join("\n  ",
            bigProgramTimes("4000 functions, started with import()", false, false, 80),
            bigProgramTimes("4000 functions, required by a program", true, false, 80),
            bigProgramTimes("4000 exports, started with import()", false, true, 80),
            bigProgramTimes("4000 exports, required by a program", true, true, 80)));
    }

    @Test
    void start_time_and_heap_per_process() throws Exception {
        assumeTrue(Files.isDirectory(ROM), "transpile the ROM first");
        var processes = CoreConfig.maxProcesses;
        CoreConfig.maxProcesses = 512;
        try {
            var out = new ArrayList<String>();
            out.add(startTimes("no modules", true, false, "[]", 250));
            out.add(startTimes("ROM modules, kept sources", true, false, MODULES, 250));
            out.add(startTimes("ROM modules, GraalJS's own cache", false, false, MODULES, 250));
            out.add(startTimes("ROM modules, kept sources, GC between", true, true, MODULES, 150));
            out.add(startTimes("ROM modules, GraalJS's own cache, GC between", false, true, MODULES, 150));
            out.add(startTimes("ROM modules, nothing shared (parsed anew)", false, true, false, MODULES, 150));
            out.add(heapPerProcess("no modules", "[]", 50, 200));
            out.add(heapPerProcess("ROM modules", MODULES, 50, 200));
            System.out.println("GraalJS process start (Phase 18.3):\n  " + String.join("\n  ", out));
        } finally {
            CoreConfig.maxProcesses = processes;
        }
    }
}
