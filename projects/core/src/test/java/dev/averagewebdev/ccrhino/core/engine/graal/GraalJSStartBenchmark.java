// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import dev.averagewebdev.ccrhino.core.CoreConfig;
import dev.averagewebdev.ccrhino.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.engine.MachineEnvironment;
import dev.averagewebdev.ccrhino.core.engine.MachineTimers;
import dev.averagewebdev.ccrhino.core.filesystem.FileMount;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Phase 18.3: the start time and heap of a GraalJS process that loads ROM modules, with and without the kept ROM
 * sources ({@link ModuleSources}). Thresholds of 18.0: median start ≤ 5 ms, p95 ≤ 10 ms, ≤ 300 KiB per live process.
 * Not part of the normal run: {@code CC_RHINO_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*GraalJSStartBenchmark*'};
 * the numbers are in the test's standard output. Needs the transpiled ROM ({@code :core:transpileTypeScript}): GraalJS's
 * build (native ES modules) since Phase 18.4.
 */
@EnabledIfEnvironmentVariable(named = "CC_RHINO_BENCHMARK", matches = "1")
class GraalJSStartBenchmark {
    private static final Path ROM = Path.of("build/generated/js-graal/rom");
    /** ROM modules that load on GraalJS before the ROM's process model moves (18.5). */
    private static final String MODULES = "['path', 'events', 'geometry', 'color', 'util', 'os', 'config', 'term']";

    /** {@code probe.mark(what)}: a time stamp; {@code probe.gc()}: a full collection. */
    public static final class Probe implements IComputerAPI {
        final List<Long> spawned = Collections.synchronizedList(new ArrayList<>());
        final List<Long> ready = Collections.synchronizedList(new ArrayList<>());
        final List<String> notes = Collections.synchronizedList(new ArrayList<>());
        volatile boolean done;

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
                case "done" -> done = true;
                default -> notes.add(what);
            }
        }

        @ScriptFunction
        public final void gc() {
            System.gc();
        }
    }

    /** A native module without functions: enough for ROM modules that only take a reference at load time. */
    private static IComputerAPI empty(String name) {
        return new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[]{ name };
            }
        };
    }

    private static GraalJSMachine boot(Probe probe, String bios, String program) throws Exception {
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
        var fs = new FileSystem("hdd", new MemoryMount().addFile("prog.js", program));
        fs.mountRom("rom", "rom", new FileMount(ROM));
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(probe, empty("internal/system"), empty("internal/fs")), ApiMethodSupplier.create(List.of()), "bench", fs, () -> {
            }, timers, kernel);
        var machine = new GraalJSMachine(environment, bios);
        kernel.boot(machine);
        return machine;
    }

    private static void drive(GraalJSMachine machine, java.util.function.BooleanSupplier done) {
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
        if (process.pid === 1) probe.mark('modules required: ' + require.cache.size);
        """;

    private static String startTimes(String label, boolean keep, boolean gc, String modules, int runs) throws Exception {
        return startTimes(label, keep, false, gc, modules, runs);
    }

    private static String startTimes(String label, boolean keep, boolean unshared, boolean gc, String modules, int runs) throws Exception {
        ModuleSources.keepRom = keep;
        ModuleSources.unshared = unshared;
        try {
            var probe = new Probe();
            var machine = boot(probe, SEQUENTIAL.formatted(runs, gc), PROGRAM.formatted(modules));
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
                times.get((int) (times.size() * 0.95)), times.getLast(), probe.notes.isEmpty() ? "" : "  " + probe.notes.stream().filter(n -> n.startsWith("modules")).toList());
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
