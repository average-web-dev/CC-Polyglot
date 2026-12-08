// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package bench;

import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The benchmark: one engine variant and one section per JVM (see run-bench.sh). Results are appended to a TSV file
 * as {@code variant, section, case, metric, value} rows; report.py turns them into tables.
 *
 * <p>Variants: {@code rhino} (today's setup: interpreter, ROM compiled by babel-preset-rhino), {@code rhino-opt9}
 * (Rhino's compiled mode, same code; for reference, it cannot capture continuations), {@code graal} (GraalJS running
 * the same Rhino-lowered code) and {@code graal-native} (GraalJS running ROM and workloads compiled without the Rhino
 * lowering, i.e. native classes / async / block scoping). {@code graal-native-limit} / {@code graal-native-listener}
 * add a statement limit / a statement execution listener to graal-native, to measure what they cost.
 * {@code rhino-shared} (interpreter), {@code rhino-compiled} (compiled mode) and {@code rhino-aot} (compiled mode,
 * classes generated ahead of time by the {@code precompile} section) compile every script once per JVM and share it
 * between all contexts.
 */
public final class Bench {
    /** The libraries a typical process loads (design (b) loads them once per process). */
    private static final List<String> PRELUDE = List.of(
        "/rom/lib/util", "/rom/lib/path", "/rom/lib/geometry", "/rom/lib/color", "/rom/lib/internal/emitter",
        "/rom/lib/internal/shell/syntax");

    private static final List<String> WORKLOADS = List.of(
        "util", "shell", "vi", "games", "geometry", "path", "args", "emitter", "json", "async", "cpu");

    private static final long WARMUP_MS = Long.getLong("bench.warmupMs", 3000);
    private static final int MIN_SAMPLES = Integer.getInteger("bench.samples", 40);
    private static final long MIN_MEASURE_MS = Long.getLong("bench.measureMs", 2000);
    private static final long WARMUP_SECTION_MS = Long.getLong("bench.warmupSectionMs", 8000);

    private final String variant;
    private final Engine engine;
    private final PrintWriter out;

    private Bench(String variant, Engine engine, PrintWriter out) {
        this.variant = variant;
        this.engine = engine;
        this.out = out;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("Usage: Bench <variant> <section> <results.tsv>   (paths via -Dbench.rom, -Dbench.workloads, -Dbench.helpers)");
            System.exit(2);
        }
        long mainStart = System.nanoTime();
        var variant = args[0];
        var section = args[1];
        var sources = new Sources(Path.of(System.getProperty("bench.rom")), Path.of(System.getProperty("bench.workloads")),
            Path.of(System.getProperty("bench.helpers")));

        try (var out = new PrintWriter(Files.newBufferedWriter(Path.of(args[2]), StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
            long engineStart = System.nanoTime();
            Engine engine = switch (variant) {
                case "rhino" -> new RhinoEngine(sources, -1);
                case "rhino-opt9" -> new RhinoEngine(sources, 9);
                case "rhino-shared" -> new RhinoEngine(sources, -1, RhinoEngine.Scripts.SHARED, null);
                case "rhino-compiled" -> new RhinoEngine(sources, 9, RhinoEngine.Scripts.SHARED, null);
                case "rhino-aot" -> section.equals("precompile") ? null
                    : new RhinoEngine(sources, 9, RhinoEngine.Scripts.AOT, Path.of(System.getProperty("bench.aot")));
                case "graal", "graal-native" -> new GraalEngine(sources, "none");
                case "graal-native-limit" -> new GraalEngine(sources, "limit");
                case "graal-native-listener" -> new GraalEngine(sources, "listener");
                default -> throw new IllegalArgumentException(variant);
            };
            long engineEnd = System.nanoTime();
            if (engine == null) {
                new Bench(variant, null, out).precompile(sources, Path.of(System.getProperty("bench.aot")));
                return;
            }
            try (engine) {
                var bench = new Bench(variant, engine, out);
                if (engine instanceof GraalEngine graal) {
                    bench.row("jvm", section, "truffle_optimizing_runtime", graal.runtimeName().equals("Interpreted") ? 0 : 1);
                }
                switch (section) {
                    case "cold" -> bench.cold(mainStart, engineStart, engineEnd);
                    case "workloads" -> bench.workloads();
                    case "warmup" -> bench.warmup();
                    case "context" -> bench.contextCreation();
                    case "suspend" -> bench.suspend();
                    case "tick" -> bench.tick();
                    case "tickblock" -> bench.tickBlock();
                    case "heap" -> bench.heap();
                    case "process" -> bench.process();
                    default -> throw new IllegalArgumentException(section);
                }
                bench.jvmTotals(section);
            }
        }
    }

    private void row(String section, String name, String metric, double value) {
        out.printf(Locale.ROOT, "%s\t%s\t%s\t%s\t%.4f%n", variant, section, name, metric, value);
        out.flush();
        System.out.printf(Locale.ROOT, "%-12s %-10s %-24s %-16s %12.4f%n", variant, section, name, metric, value);
    }

    private static double ms(long nanos) {
        return nanos / 1e6;
    }

    /** Median and p95 (nearest rank) of samples in nanoseconds, reported in ms. */
    private void stats(String section, String name, List<Long> samples, String unit, double scale) {
        var sorted = samples.stream().mapToLong(Long::longValue).sorted().toArray();
        double median = sorted[(sorted.length - 1) / 2] / scale;
        double p95 = sorted[(int) Math.ceil(0.95 * sorted.length) - 1] / scale;
        double mean = Arrays.stream(sorted).average().orElse(0) / scale;
        row(section, name, "median_" + unit, median);
        row(section, name, "p95_" + unit, p95);
        row(section, name, "mean_" + unit, mean);
        row(section, name, "samples", sorted.length);
    }

    private static long threadCpu() {
        return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
    }

    private static long processCpu() {
        return ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime();
    }

    private Engine.Ctx preludeContext() {
        var ctx = engine.newContext();
        for (var id : PRELUDE) ctx.require(id);
        return ctx;
    }

    // ---------------------------------------------------------------------------------------------------- sections

    /** Times since JVM start up to the first useful result, in a fresh JVM. */
    private void cold(long mainStart, long engineStart, long engineEnd) {
        long jvmStartMs = ManagementFactory.getRuntimeMXBean().getStartTime();
        long nowMs = System.currentTimeMillis();
        long sinceMain = System.nanoTime() - mainStart;
        // Wall time from JVM start to main() is estimated from the JVM's start timestamp (ms resolution).
        double jvmToMain = (nowMs - jvmStartMs) - ms(sinceMain);
        row("cold", "jvm_to_main", "ms", jvmToMain);
        row("cold", "engine_init", "ms", ms(engineEnd - engineStart));
        long t0 = System.nanoTime();
        var ctx = engine.newContext();
        long t1 = System.nanoTime();
        for (var id : PRELUDE) ctx.require(id);
        long t2 = System.nanoTime();
        var w = ctx.require("/bench/util");
        ctx.run(w);
        long t3 = System.nanoTime();
        var ctx2 = engine.newContext();
        for (var id : PRELUDE) ctx2.require(id);
        long t4 = System.nanoTime();
        row("cold", "first_context", "ms", ms(t1 - t0));
        row("cold", "first_prelude", "ms", ms(t2 - t1));
        row("cold", "first_util_run", "ms", ms(t3 - t2));
        row("cold", "second_context_with_prelude", "ms", ms(t4 - t3));
        row("cold", "main_to_first_result", "ms", ms(t3 - mainStart));
        row("cold", "jvm_to_first_result", "ms", jvmToMain + ms(t3 - mainStart));
        ctx.close();
        ctx2.close();
    }

    /** Each workload: warm up, then median / p95 per iteration, with thread and process CPU over the measured part. */
    private void workloads() {
        var ctx = preludeContext();
        for (var name : WORKLOADS) {
            var module = ctx.require("/bench/" + name);
            long warmEnd = System.nanoTime() + WARMUP_MS * 1_000_000;
            int warm = 0;
            while (System.nanoTime() < warmEnd || warm < 5) {
                ctx.run(module);
                warm++;
            }
            var samples = new ArrayList<Long>();
            long cpu0 = threadCpu(), proc0 = processCpu(), wall0 = System.nanoTime();
            long measureEnd = wall0 + MIN_MEASURE_MS * 1_000_000;
            while (samples.size() < MIN_SAMPLES || System.nanoTime() < measureEnd) {
                long s = System.nanoTime();
                ctx.run(module);
                samples.add(System.nanoTime() - s);
            }
            long wall = System.nanoTime() - wall0, cpu = threadCpu() - cpu0, proc = processCpu() - proc0;
            stats("workload", name, samples, "ms", 1e6);
            row("workload", name, "warmup_iterations", warm);
            row("workload", name, "thread_cpu_per_iter_ms", ms(cpu) / samples.size());
            row("workload", name, "process_cpu_per_iter_ms", ms(proc) / samples.size());
            row("workload", name, "wall_per_iter_ms", ms(wall) / samples.size());
        }
        ctx.close();
    }

    /**
     * The warm-up curve: each workload runs for {@code bench.warmupSectionMs} from cold (in the same order and context
     * as {@link #workloads}, so later workloads find shared ROM code already warm). Steady state is the median of the
     * last quarter of the iterations; time to steady state is when the rolling median of 5 iterations last rose above
     * 1.1 × steady state.
     */
    private void warmup() {
        var ctx = preludeContext();
        long[] windows = { 0, 1000, 2000, 4000, 8000, Long.MAX_VALUE };
        for (var name : WORKLOADS) {
            var module = ctx.require("/bench/" + name);
            var at = new ArrayList<Long>();
            var durations = new ArrayList<Long>();
            long start = System.nanoTime(), end = start + WARMUP_SECTION_MS * 1_000_000;
            while (System.nanoTime() < end || durations.size() < 20) {
                long s = System.nanoTime();
                ctx.run(module);
                at.add(s - start);
                durations.add(System.nanoTime() - s);
            }
            int n = durations.size();
            double steady = median(durations.subList(n - Math.max(1, n / 4), n));
            long steadyAt = 0;
            for (int i = 0; i + 5 <= n; i++) {
                if (median(durations.subList(i, i + 5)) > 1.1 * steady) steadyAt = at.get(Math.min(n - 1, i + 5));
            }
            row("warmup", name, "first_iter_ms", ms(durations.get(0)));
            row("warmup", name, "steady_ms", ms((long) steady));
            row("warmup", name, "time_to_steady_ms", ms(steadyAt));
            row("warmup", name, "iterations", n);
            for (int w = 0; w + 1 < windows.length; w++) {
                var in = new ArrayList<Long>();
                for (int i = 0; i < n; i++) {
                    long t = at.get(i) / 1_000_000;
                    if (t >= windows[w] && t < windows[w + 1]) in.add(durations.get(i));
                }
                if (!in.isEmpty()) row("warmup", name, "median_ms_from_" + windows[w] + "ms", ms((long) median(in)));
            }
        }
        ctx.close();
    }

    private static double median(List<Long> values) {
        var sorted = values.stream().mapToLong(Long::longValue).sorted().toArray();
        return sorted[(sorted.length - 1) / 2];
    }

    /** Creating a context (warm): bare, and with the prelude loaded. */
    private void contextCreation() {
        for (var withPrelude : new boolean[]{ false, true }) {
            var name = withPrelude ? "with_prelude" : "bare";
            int warm = withPrelude ? 30 : 100, count = withPrelude ? 100 : 300;
            for (int i = 0; i < warm; i++) (withPrelude ? preludeContext() : engine.newContext()).close();
            var samples = new ArrayList<Long>();
            for (int i = 0; i < count; i++) {
                long s = System.nanoTime();
                var ctx = withPrelude ? preludeContext() : engine.newContext();
                samples.add(System.nanoTime() - s);
                ctx.close();
            }
            stats("context", name, samples, "ms", 1e6);
        }
    }

    /** Suspend/resume round trips: batches of 2 000, 10 warm-up batches, 30 measured; per round trip in µs. */
    private void suspend() throws Exception {
        int batch = 2_000;
        for (var mode : engine.suspendModes()) {
            var ctx = preludeContext();
            for (int i = 0; i < 10; i++) ctx.suspendResume(mode, batch);
            var samples = new ArrayList<Long>();
            for (int i = 0; i < 30; i++) samples.add(ctx.suspendResume(mode, batch));
            stats("suspend", mode, samples.stream().map(ns -> ns / batch).toList(), "us", 1e3);
            ctx.close();
        }
    }

    /** N computers each handle one event per tick, sequentially on one thread (computer_threads = 1). */
    private void tick() {
        for (int n : new int[]{ 10, 50, 200 }) {
            var contexts = new ArrayList<Engine.Ctx>();
            var modules = new ArrayList<Object>();
            for (int i = 0; i < n; i++) {
                var ctx = preludeContext();
                contexts.add(ctx);
                modules.add(ctx.require("/bench/tick"));
            }
            for (int t = 0; t < 100; t++) for (int i = 0; i < n; i++) contexts.get(i).run(modules.get(i));
            var samples = new ArrayList<Long>();
            long cpu0 = threadCpu();
            for (int t = 0; t < 200; t++) {
                long s = System.nanoTime();
                for (int i = 0; i < n; i++) contexts.get(i).run(modules.get(i));
                samples.add(System.nanoTime() - s);
            }
            long cpu = threadCpu() - cpu0;
            stats("tick", "n" + n, samples, "ms", 1e6);
            row("tick", "n" + n, "max_ms", ms(samples.stream().mapToLong(Long::longValue).max().orElse(0)));
            row("tick", "n" + n, "thread_cpu_per_tick_ms", ms(cpu) / samples.size());
            row("tick", "n" + n, "share_of_50ms_budget_pct", 100 * ms(samples.stream().mapToLong(Long::longValue).sorted().toArray()[samples.size() / 2]) / 50);
            contexts.forEach(Engine.Ctx::close);
        }
    }

    /**
     * Design (b): as {@link #tick}, but every computer is a script on its own virtual thread that blocks in a host call
     * until its event arrives; the tick hands the events out one computer at a time and waits until each blocks again.
     */
    private void tickBlock() throws InterruptedException {
        for (int n : new int[]{ 10, 50, 200 }) {
            var contexts = new ArrayList<Engine.Ctx>();
            var blocked = new ArrayList<Engine.Blocked>();
            for (int i = 0; i < n; i++) {
                var ctx = preludeContext();
                contexts.add(ctx);
                blocked.add(ctx.startBlocking(ctx.require("/bench/tick")));
            }
            for (int t = 0; t < 100; t++) for (var b : blocked) b.step();
            var samples = new ArrayList<Long>();
            long cpu0 = threadCpu(), proc0 = processCpu();
            for (int t = 0; t < 200; t++) {
                long s = System.nanoTime();
                for (var b : blocked) b.step();
                samples.add(System.nanoTime() - s);
            }
            long cpu = threadCpu() - cpu0, proc = processCpu() - proc0;
            stats("tickblock", "n" + n, samples, "ms", 1e6);
            row("tickblock", "n" + n, "max_ms", ms(samples.stream().mapToLong(Long::longValue).max().orElse(0)));
            row("tickblock", "n" + n, "driver_thread_cpu_per_tick_ms", ms(cpu) / samples.size());
            row("tickblock", "n" + n, "process_cpu_per_tick_ms", ms(proc) / samples.size());
            row("tickblock", "n" + n, "share_of_50ms_budget_pct", 100 * ms(samples.stream().mapToLong(Long::longValue).sorted().toArray()[samples.size() / 2]) / 50);
            for (var b : blocked) b.stop();
            contexts.forEach(Engine.Ctx::close);
        }
    }

    /** Ahead-of-time compilation of the ROM and the workloads with Rhino's ClassCompiler (the one-time cost). */
    private void precompile(Sources sources, Path out) throws java.io.IOException {
        for (int level : new int[]{ -1, 0, 1, 9 }) row("precompile", "set_opt_" + level, "effective_opt_level", RhinoEngine.effectiveOptimizationLevel(level));
        long t0 = System.nanoTime();
        var result = RhinoEngine.precompile(sources, out);
        long t1 = System.nanoTime();
        row("precompile", "rom_and_workloads", "ms", ms(t1 - t0));
        row("precompile", "rom_and_workloads", "modules", result[0]);
        row("precompile", "rom_and_workloads", "failed", result[1]);
        row("precompile", "rom_and_workloads", "class_files", result[2]);
        row("precompile", "rom_and_workloads", "class_kib", result[3] / 1024.0);
        jvmTotals("precompile");
    }

    private static long usedHeapAfterGc() throws InterruptedException {
        long used = Long.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            System.gc();
            Thread.sleep(150);
            used = Math.min(used, ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed());
        }
        return used;
    }

    /** The program a process runs in the {@code process} section (only its module is loaded: top level, no main). */
    private static final String PROGRAM = System.getProperty("bench.program", "/rom/os/bin/ls");

    /**
     * Gate 4 of Phase 18 (#83): what starting a process costs. Design (b) ({@code graal*}, {@code rhino-aot}): a fresh
     * context from the shared engine, the prelude, then the program module. Today ({@code rhino}, {@code rhino-shared}):
     * the program loaded with {@code require.uncached} in the computer's long-lived context (the prelude is already
     * there). Heap: N computers × 3 processes; design (b) keeps 3N contexts, today N contexts holding 3 program
     * modules each.
     */
    private void process() throws InterruptedException {
        boolean today = variant.equals("rhino") || variant.equals("rhino-shared") || variant.equals("rhino-opt9");
        // First start in this JVM (the engine exists already, nothing else ran).
        long t0 = System.nanoTime();
        var computer = today ? preludeContext() : null;
        long t1 = System.nanoTime();
        var first = today ? null : preludeContext();
        if (today) computer.requireUncached(PROGRAM);
        else first.require(PROGRAM);
        long t2 = System.nanoTime();
        if (today) row("process", "first", "boot_ms", ms(t1 - t0));
        row("process", "first", "start_ms", ms(t2 - t1));
        if (first != null) first.close();

        // Later starts: 30 warm-up starts, then at least 100 samples.
        var samples = new ArrayList<Long>();
        for (int i = 0; i < 130; i++) {
            long s = System.nanoTime();
            if (today) {
                computer.requireUncached(PROGRAM);
            } else {
                var ctx = preludeContext();
                ctx.require(PROGRAM);
                long e = System.nanoTime();
                ctx.close();
                if (i >= 30) samples.add(e - s);
                continue;
            }
            if (i >= 30) samples.add(System.nanoTime() - s);
        }
        stats("process", "start", samples, "ms", 1e6);
        if (computer != null) computer.close();

        for (int n : new int[]{ 1, 50, 200 }) {
            long before = usedHeapAfterGc();
            var contexts = new ArrayList<Engine.Ctx>();
            var keep = new ArrayList<Object>();
            for (int i = 0; i < n; i++) {
                if (today) {
                    var ctx = preludeContext();
                    for (int p = 0; p < 3; p++) keep.add(ctx.requireUncached(PROGRAM));
                    contexts.add(ctx);
                } else {
                    for (int p = 0; p < 3; p++) {
                        var ctx = preludeContext();
                        keep.add(ctx.require(PROGRAM));
                        contexts.add(ctx);
                    }
                }
            }
            long after = usedHeapAfterGc();
            row("process", "computers_" + n, "kib_per_computer", (after - before) / 1024.0 / n);
            row("process", "computers_" + n, "kib_per_process", (after - before) / 1024.0 / n / 3);
            row("process", "computers_" + n, "total_mib", (after - before) / 1024.0 / 1024.0);
            keep.clear();
            contexts.forEach(Engine.Ctx::close);
            contexts.clear();
        }
    }

    /** Retained heap per context after a full GC: N contexts with the prelude (and N bare ones), kept alive. */
    private void heap() throws InterruptedException {
        // Warm the engine first, so shared code (parsed sources, interpreter classes) is not counted per context.
        preludeContext().close();
        for (var withPrelude : new boolean[]{ false, true }) {
            for (int n : new int[]{ 1, 50, 200 }) {
                var name = (withPrelude ? "prelude_n" : "bare_n") + n;
                long before = usedHeapAfterGc();
                var contexts = new ArrayList<Engine.Ctx>();
                for (int i = 0; i < n; i++) contexts.add(withPrelude ? preludeContext() : engine.newContext());
                long after = usedHeapAfterGc();
                row("heap", name, "kib_per_context", (after - before) / 1024.0 / n);
                row("heap", name, "total_mib", (after - before) / 1024.0 / 1024.0);
                contexts.forEach(Engine.Ctx::close);
                contexts.clear();
            }
        }
    }

    /**
     * CPU of the JIT compiler threads (ms), from /proc/self/task (Linux; HotSpot's compiler threads are not visible
     * to ThreadMXBean): [all threads whose (15-character) name contains "Compi" (C1, C2, Truffle) or starts with
     * "JVMCI" (Graal / libgraal: "JVMCI-native CompilerThread" is cut to "JVMCI-native Co"),
     * only Truffle's background compiler threads]. Resolution: one clock tick (10 ms).
     */
    private static double[] compilerThreadCpu() {
        double all = 0, truffle = 0;
        try (var tasks = Files.list(Path.of("/proc/self/task"))) {
            for (var task : (Iterable<Path>) tasks::iterator) {
                String stat;
                try {
                    stat = Files.readString(task.resolve("stat"));
                } catch (java.io.IOException e) {
                    continue; // The thread has ended.
                }
                int open = stat.indexOf('('), close = stat.lastIndexOf(')');
                var name = stat.substring(open + 1, close);
                var fields = stat.substring(close + 2).split(" ");
                // Fields after the name: state is index 0, utime 11, stime 12 (clock ticks, 100 per second).
                double cpuMs = (Long.parseLong(fields[11]) + Long.parseLong(fields[12])) * 10.0;
                if (name.contains("Compi") || name.startsWith("JVMCI")) all += cpuMs;
                if (name.startsWith("TruffleCompi")) truffle += cpuMs;
            }
        } catch (java.io.IOException | RuntimeException e) {
            return new double[]{ -1, -1 };
        }
        return new double[]{ all, truffle };
    }

    /** GC time / count, peak heap (sum of the heap pools' peaks: an upper bound) and CPU of this JVM. */
    private void jvmTotals(String section) {
        long gcTime = 0, gcCount = 0;
        for (var gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            gcTime += Math.max(0, gc.getCollectionTime());
            gcCount += Math.max(0, gc.getCollectionCount());
        }
        long peak = 0;
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.getPeakUsage() != null) peak += pool.getPeakUsage().getUsed();
        }
        long metaspace = 0, metaspacePeak = 0, codeCache = 0, codeCachePeak = 0;
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.NON_HEAP) continue;
            if (pool.getName().equals("Metaspace")) {
                metaspace += pool.getUsage().getUsed();
                metaspacePeak += pool.getPeakUsage().getUsed();
            } else if (pool.getName().startsWith("CodeHeap") || pool.getName().equals("CodeCache")) {
                codeCache += pool.getUsage().getUsed();
                codeCachePeak += pool.getPeakUsage().getUsed();
            }
        }
        row("jvm", section, "metaspace_mib", metaspace / 1024.0 / 1024.0);
        row("jvm", section, "metaspace_peak_mib", metaspacePeak / 1024.0 / 1024.0);
        row("jvm", section, "code_cache_mib", codeCache / 1024.0 / 1024.0);
        row("jvm", section, "code_cache_peak_mib", codeCachePeak / 1024.0 / 1024.0);
        var compilation = ManagementFactory.getCompilationMXBean();
        if (compilation != null && compilation.isCompilationTimeMonitoringSupported()) {
            row("jvm", section, "hotspot_compilation_ms", compilation.getTotalCompilationTime());
        }
        var threads = compilerThreadCpu();
        row("jvm", section, "compiler_threads_cpu_ms", threads[0]);
        row("jvm", section, "truffle_compiler_threads_cpu_ms", threads[1]);
        row("jvm", section, "gc_time_ms", gcTime);
        row("jvm", section, "gc_count", gcCount);
        row("jvm", section, "peak_heap_mib", peak / 1024.0 / 1024.0);
        row("jvm", section, "process_cpu_ms", ms(processCpu()));
        row("jvm", section, "uptime_ms", ManagementFactory.getRuntimeMXBean().getUptime());
    }
}
