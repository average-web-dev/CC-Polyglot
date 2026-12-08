// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import org.graalvm.polyglot.io.IOAccess;

import javax.management.NotificationEmitter;
import java.lang.management.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Phase 18.0, gate 1 (#83): what one process that allocates without bound does to the JVM, and whether a heap guard
 * can stop it. Run in its own JVM with a small heap, e.g. {@code JVM_OPTS=-Xmx256m run-sandbox.sh MemoryProbe.java guard}.
 * <p>
 * Processes are contexts of one shared engine on virtual threads. The "attacker" fills an array; ten "bystanders"
 * do a little work every 50 ms (like computers handling events). Modes:
 * <ul>
 *   <li>{@code none}: no guard, see who gets the OutOfMemoryError and whether the JVM recovers;</li>
 *   <li>{@code guard}: a collection-usage threshold on the old generation; when it is exceeded after a GC, the guard
 *   cancels the process that allocated most since the last check ({@code close(true)}). Allocation per process comes
 *   from JFR's {@code jdk.ObjectAllocationSample} events, which name the virtual thread (ThreadMXBean reports -1 for
 *   virtual threads);</li>
 *   <li>{@code leak}: like guard, but the attacker leaks a little per event (it is mostly not running when the guard
 *   fires) and a "churner" allocates more garbage than the leaker without keeping any.</li>
 * </ul>
 */
public final class MemoryProbe {
    static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    static final com.sun.management.ThreadMXBean SUN_THREADS = (com.sun.management.ThreadMXBean) THREADS;
    static final long START = System.nanoTime();

    static final class Proc {
        final String name;
        final Context context;
        volatile Thread thread;
        final AtomicLong allocated = new AtomicLong();   // bytes, from JFR allocation samples of the process thread
        volatile long lastChecked;
        final AtomicInteger beats = new AtomicInteger();
        volatile long lastBeat = System.nanoTime();
        volatile long maxGapMs;
        volatile String outcome = "running";
        volatile boolean inJs;                            // inside an eval (not waiting for the next event)
        volatile long inJsSince;

        Proc(String name, Context context) {
            this.name = name;
            this.context = context;
        }
    }

    static final ConcurrentHashMap<Long, Proc> BY_THREAD = new ConcurrentHashMap<>();
    static final AtomicLong SAMPLES = new AtomicLong();

    /** Per-process allocation from JFR allocation samples (sampled, weighted by the bytes they stand for). */
    static void startAllocationSampling() {
        var stream = new jdk.jfr.consumer.RecordingStream();
        stream.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
        stream.setMaxAge(java.time.Duration.ofSeconds(5));
        stream.onEvent("jdk.ObjectAllocationSample", event -> {
            SAMPLES.incrementAndGet();
            var thread = event.getThread("eventThread");
            if (thread == null) return;
            var proc = BY_THREAD.get(thread.getJavaThreadId());
            if (proc != null) proc.allocated.addAndGet(event.getLong("weight"));
        });
        stream.startAsync();
    }

    static Engine engine;
    static final List<Proc> PROCS = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws Exception {
        var mode = args.length > 0 ? args[0] : "none";
        engine = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
        var max = Runtime.getRuntime().maxMemory();
        log("mode " + mode + ", max heap " + mb(max) + " MiB, GC " + ManagementFactory.getGarbageCollectorMXBeans().stream().map(GarbageCollectorMXBean::getName).toList()
            + ", GraalJS " + engine.getVersion() + " (" + engine.getImplementationName() + "), java " + Runtime.version());
        accountingSupport();

        var oomThreads = new CopyOnWriteArrayList<String>();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> oomThreads.add(t.getName() + ": " + e));

        if (!mode.equals("none")) {
            startAllocationSampling();
            installGuard(mode);
        }

        for (int i = 0; i < 10; i++) startBystander("bystander-" + i);
        if (mode.equals("leak")) {
            startProc("churner", "(() => { let n = 0; for (let i = 0; i < 6; i++) n += new Array(1e5).fill(i).length; return n; })()", 20);
        }
        var attacker = mode.equals("leak") ? startProc("attacker", """
                (() => { globalThis.keep = globalThis.keep || []; keep.push(new Array(1e5).fill(Math.random())); return keep.length; })()""", 50)
            : startProc("attacker", "let a = []; for (;;) a.push(new Array(1e5).fill(Math.random()));", 0);

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        long lastLog = 0;
        String mainOom = "no";
        while (System.nanoTime() < deadline && attacker.outcome.equals("running")) {
            try {
                Thread.sleep(100);
                if (System.nanoTime() - lastLog > 2_000_000_000L) {
                    lastLog = System.nanoTime();
                    var sb = new StringBuilder("heap used ").append(mb(used())).append(" MiB; sampled allocation MiB:");
                    for (var p : PROCS) if (!p.name.startsWith("bystander-")) sb.append(' ').append(p.name).append('=').append(mb(p.allocated.get()));
                    sb.append(", bystanders=").append(mb(PROCS.stream().filter(p -> p.name.startsWith("bystander-")).mapToLong(p -> p.allocated.get()).sum()));
                    sb.append("; bystander beats ").append(PROCS.stream().filter(p -> p.name.startsWith("bystander-")).mapToInt(p -> p.beats.get()).sum());
                    log(sb.toString());
                }
            } catch (OutOfMemoryError e) {
                if (mainOom.equals("no")) mainOom = "main (the server thread's stand-in) got OutOfMemoryError after " + (System.nanoTime() - START) / 1_000_000 + " ms";
            }
        }
        log(mainOom);
        log("attacker: " + attacker.outcome);
        for (var p : PROCS) if (p != attacker && !p.name.startsWith("bystander-")) log(p.name + ": " + p.outcome);
        if (attacker.outcome.equals("running")) {
            log("attacker still running after 40 s; closing it");
            closeQuietly(attacker);
        }

        // Recovery: do the bystanders keep going, and can a new process start?
        int before = PROCS.stream().filter(p -> p.name.startsWith("bystander-")).mapToInt(p -> p.beats.get()).sum();
        Thread.sleep(3000);
        System.gc();
        int after = PROCS.stream().filter(p -> p.name.startsWith("bystander-")).mapToInt(p -> p.beats.get()).sum();
        log("after the attacker ended: heap used " + mb(used()) + " MiB after GC; bystander beats in 3 s: " + (after - before));
        for (var p : PROCS) if (p.name.startsWith("bystander-")) log(p.name + ": " + p.outcome + ", beats " + p.beats.get() + ", longest gap " + p.maxGapMs + " ms");
        log("JFR allocation samples seen: " + SAMPLES.get());
        try (var c = newContext()) {
            log("new process after the attack: " + c.eval("js", "[1, 2, 3].map(x => x * 2).join(',')"));
        } catch (Throwable t) {
            log("new process after the attack FAILED: " + describe(t));
        }
        log("uncaught errors in other threads: " + oomThreads);
        for (var p : PROCS) closeQuietly(p);
        engine.close();
        System.exit(0);
    }

    static void accountingSupport() throws Exception {
        log("ThreadMXBean: allocated memory supported " + SUN_THREADS.isThreadAllocatedMemorySupported() + ", enabled "
            + SUN_THREADS.isThreadAllocatedMemoryEnabled() + ", CPU time supported " + THREADS.isThreadCpuTimeSupported());
        var inside = new AtomicReference<String>();
        var vt = Thread.ofVirtual().unstarted(() -> {
            long a = SUN_THREADS.getCurrentThreadAllocatedBytes();
            var junk = new byte[8 << 20];
            long b = SUN_THREADS.getCurrentThreadAllocatedBytes();
            inside.set("inside a virtual thread: getCurrentThreadAllocatedBytes " + a + " -> " + b + " after 8 MiB (" + junk.length + "); "
                + "getCurrentThreadCpuTime " + THREADS.getCurrentThreadCpuTime());
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        vt.start();
        Thread.sleep(200);
        log(inside.get() + "; from outside: getThreadAllocatedBytes(vt) " + SUN_THREADS.getThreadAllocatedBytes(vt.threadId())
            + ", getThreadCpuTime(vt) " + THREADS.getThreadCpuTime(vt.threadId()));
        vt.join();
    }

    static void installGuard(String mode) {
        MemoryPoolMXBean old = null;
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP && pool.isCollectionUsageThresholdSupported()
                && (pool.getName().contains("Old") || pool.getName().contains("Tenured"))) old = pool;
        }
        if (old == null) throw new IllegalStateException("no old generation pool with a collection usage threshold");
        long max = old.getUsage().getMax() > 0 ? old.getUsage().getMax() : Runtime.getRuntime().maxMemory();
        long threshold = (long) (max * 0.6);
        old.setCollectionUsageThreshold(threshold);
        log("guard: " + old.getName() + " collection usage threshold " + mb(threshold) + " MiB (60 % of " + mb(max) + " MiB)");
        var emitter = (NotificationEmitter) ManagementFactory.getMemoryMXBean();
        var lastKill = new AtomicLong();
        var pool = old;
        emitter.addNotificationListener((notification, handback) -> {
            if (!notification.getType().equals(MemoryNotificationInfo.MEMORY_COLLECTION_THRESHOLD_EXCEEDED)) return;
            // After a kill, give the GC time to reclaim the process's heap before judging again.
            if (System.nanoTime() - lastKill.get() < 2_000_000_000L) return;
            // G1 frees old regions of a killed process only in a later mixed collection: confirm with a full GC.
            System.gc();
            long after = pool.getCollectionUsage().getUsed();
            if (after < pool.getCollectionUsageThreshold()) {
                log("guard: threshold exceeded, but " + mb(after) + " MiB after a full GC: no victim");
                return;
            }
            // The process that allocated most (JFR samples) since the last check, if there are enough samples;
            // otherwise the process that is running JS right now (a busy allocator outruns JFR's ~1 s flush).
            Proc worst = null;
            long worstDelta = 0, sum = 0;
            for (var p : PROCS) {
                if (!p.outcome.equals("running")) continue;
                long total = p.allocated.get(), delta = total - p.lastChecked;
                p.lastChecked = total;
                sum += delta;
                if (delta > worstDelta) {
                    worstDelta = delta;
                    worst = p;
                }
            }
            String why;
            if (worst != null && sum >= 16L << 20) {
                why = "biggest allocator, " + mb(worstDelta) + " of " + mb(sum) + " MiB sampled since the last check";
            } else {
                // The one that has been running JS without a break for longest (a busy allocator never returns).
                worst = PROCS.stream().filter(p -> p.outcome.equals("running") && p.inJs)
                    .min(Comparator.comparingLong(p -> p.inJsSince)).orElse(null);
                why = "too few samples (" + mb(sum) + " MiB), running JS for "
                    + (worst == null ? 0 : (System.nanoTime() - worst.inJsSince) / 1_000_000) + " ms";
            }
            log("guard: threshold exceeded (used " + mb(used()) + " MiB); victim " + (worst == null ? "none" : worst.name + " (" + why + ")"));
            if (worst != null) {
                lastKill.set(System.nanoTime());
                var victim = worst;
                victim.outcome = "cancelled by the heap guard after " + (System.nanoTime() - START) / 1_000_000 + " ms";
                Thread.ofVirtual().start(() -> closeQuietly(victim));
            }
        }, null, null);
    }

    static Context newContext() {
        return Context.newBuilder("js").engine(engine)
            .allowHostAccess(HostAccess.NONE).allowHostClassLookup(c -> false).allowIO(IOAccess.NONE)
            .allowCreateThread(false).allowCreateProcess(false).allowNativeAccess(false)
            .option("js.print", "false").option("js.load", "false").option("js.console", "false").option("js.graal-builtin", "false")
            .build();
    }

    static void startBystander(String name) {
        startProc(name, "(() => { const a = new Array(1000).fill(1); return a.reduce((x, y) => x + y, 0); })()", 50);
    }

    /** A process: runs {@code js} once (periodMs 0) or every periodMs, accounting its allocations. */
    static Proc startProc(String name, String js, long periodMs) {
        var proc = new Proc(name, newContext());
        PROCS.add(proc);
        proc.thread = Thread.ofVirtual().name(name).unstarted(() -> {
            try {
                if (periodMs == 0) {
                    proc.inJsSince = System.nanoTime();
                    proc.inJs = true;
                    proc.context.eval("js", js);
                } else {
                    for (;;) {
                        proc.inJsSince = System.nanoTime();
                        proc.inJs = true;
                        proc.context.eval("js", js);
                        proc.inJs = false;
                        proc.beats.incrementAndGet();
                        long now = System.nanoTime();
                        proc.maxGapMs = Math.max(proc.maxGapMs, (now - proc.lastBeat) / 1_000_000);
                        proc.lastBeat = now;
                        Thread.sleep(periodMs);
                    }
                }
                proc.outcome = "ended";
            } catch (Throwable t) {
                if (proc.outcome.equals("running")) proc.outcome = "failed after " + (System.nanoTime() - START) / 1_000_000 + " ms: " + describe(t);
                else proc.outcome += " (" + describe(t) + ")";
            }
        });
        BY_THREAD.put(proc.thread.threadId(), proc);
        proc.thread.start();
        return proc;
    }

    static void closeQuietly(Proc p) {
        try {
            p.context.close(true);
        } catch (Throwable t) {
            // Already closed or cancelled.
        }
    }

    static String describe(Throwable t) {
        if (t instanceof PolyglotException p) {
            var flags = new ArrayList<String>();
            if (p.isCancelled()) flags.add("cancelled");
            if (p.isResourceExhausted()) flags.add("resourceExhausted");
            if (p.isInternalError()) flags.add("INTERNAL");
            if (p.isHostException()) flags.add("host:" + p.asHostException());
            return "PolyglotException" + flags + ": " + p.getMessage();
        }
        return t.toString();
    }

    static long used() {
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    static long mb(long bytes) {
        return bytes / (1024 * 1024);
    }

    static void log(String s) {
        System.out.printf("[%6d ms] %s%n", (System.nanoTime() - START) / 1_000_000, s);
    }
}
