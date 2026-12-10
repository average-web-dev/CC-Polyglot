// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * A best-effort guard against GraalJS processes filling the heap (#19; decided by the user instead of a hard heap
 * limit, which GraalJS only has in its enterprise isolates). One per JVM, started with the first GraalJS process.
 * <p>
 * JFR's throttled {@code jdk.ObjectAllocationSample} events are kept for the last {@link #WINDOW}, per process thread
 * and in total. Every {@link #PERIOD} the guard reads the old generation's usage after the last collection (it changes
 * no threshold of the JVM, which other tools may own): when that stayed above {@value #PRESSURE_PERCENT}% of its maximum
 * for {@value #PRESSURE_CHECKS} checks in a row, the process with the most sampled allocation in the window is killed
 * like {@code SIGKILL} — if it allocated at least {@value #MIN_VICTIM_MIB} MiB and the GraalJS processes together made
 * at least {@value #MIN_JS_SHARE_PERCENT}% of all sampled allocation (otherwise the pressure is not theirs, and nobody
 * is killed). After a kill the guard waits until the usage fell below {@value #RELIEF_PERCENT}% or {@link #COOLDOWN}
 * passed. Killing the root process stops its computer.
 * <p>
 * Allocation is not retention: a process that churns through garbage can be picked instead of the one that leaks.
 * Without JFR (or an old-generation pool that reports its usage after a collection) the guard is off; that is logged.
 */
final class HeapGuard {
    private static final Logger LOG = LoggerFactory.getLogger(HeapGuard.class);

    static final int PRESSURE_PERCENT = 85;
    static final int RELIEF_PERCENT = 75;
    static final int PRESSURE_CHECKS = 3;
    static final int MIN_JS_SHARE_PERCENT = 25;
    static final long MIN_VICTIM_MIB = 16;
    static final Duration PERIOD = Duration.ofSeconds(2);
    static final Duration WINDOW = Duration.ofSeconds(10);
    static final Duration COOLDOWN = Duration.ofSeconds(10);
    private static final long MIN_VICTIM_BYTES = MIN_VICTIM_MIB * 1024 * 1024;

    private static final HeapGuard INSTANCE = new HeapGuard();

    /** The live process threads, by thread id. */
    private final Map<Long, GraalProcess> threads = new ConcurrentHashMap<>();
    /** Sampled allocation in the window, by thread id (only process threads) and in total. */
    private final Map<Long, Samples> allocated = new ConcurrentHashMap<>();
    private final Samples total = new Samples();
    private final Pressure pressure = new Pressure();
    private volatile boolean started;
    private volatile boolean enabled;
    private @Nullable MemoryPoolMXBean oldGen;

    private HeapGuard() {
    }

    static HeapGuard instance() {
        return INSTANCE;
    }

    /** Whether the guard is running (JFR and a suitable memory pool are available). */
    boolean enabled() {
        start();
        return enabled;
    }

    void register(Thread thread, GraalProcess process) {
        start();
        threads.put(thread.threadId(), process);
    }

    void unregister(Thread thread) {
        threads.remove(thread.threadId());
        allocated.remove(thread.threadId());
    }

    /** Count {@code bytes} of sampled allocation by a thread (JFR, or a test). */
    void sampled(long threadId, long bytes) {
        var now = System.nanoTime();
        total.add(now, bytes);
        if (!threads.containsKey(threadId)) return;
        allocated.computeIfAbsent(threadId, id -> new Samples()).add(now, bytes);
    }

    private void start() {
        if (started) return;
        synchronized (this) {
            if (started) return;
            started = true;
            oldGen = findOldGen();
            enabled = oldGen != null && startRecording();
            if (enabled) {
                var executor = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("CC: Polyglot GraalJS heap guard").factory());
                executor.scheduleWithFixedDelay(this::poll, PERIOD.toMillis(), PERIOD.toMillis(), TimeUnit.MILLISECONDS);
                LOG.info("GraalJS heap guard on: the old generation above {}% after collections kills the biggest GraalJS allocator", PRESSURE_PERCENT);
            } else {
                LOG.warn("GraalJS heap guard off: no JFR allocation sampling or no old-generation pool reporting its usage after a collection");
            }
        }
    }

    private boolean startRecording() {
        try {
            var stream = new RecordingStream();
            stream.enable("jdk.ObjectAllocationSample").with("throttle", "150/s");
            stream.onEvent("jdk.ObjectAllocationSample", this::onSample);
            stream.setReuse(true);
            stream.startAsync();
            return true;
        } catch (RuntimeException | Error e) {
            LOG.warn("Cannot record JFR allocation samples for the GraalJS heap guard", e);
            return false;
        }
    }

    private void onSample(RecordedEvent event) {
        var thread = event.getThread("eventThread");
        if (thread == null) return;
        sampled(thread.getJavaThreadId(), event.getLong("weight"));
    }

    private static @Nullable MemoryPoolMXBean findOldGen() {
        MemoryPoolMXBean old = null;
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.HEAP || pool.getCollectionUsage() == null) continue;
            var max = pool.getUsage().getMax();
            if (max <= 0) continue;
            var name = pool.getName().toLowerCase(Locale.ROOT);
            if (name.contains("old") || name.contains("tenured")) return pool;
            if (old == null || max > old.getUsage().getMax()) old = pool;
        }
        return old;
    }

    private void poll() {
        try {
            var pool = oldGen;
            if (pool == null) return;
            var usage = pool.getCollectionUsage();
            var max = pool.getUsage().getMax();
            if (usage == null || max <= 0) return;
            if (pressure.update(usage.getUsed() * 100 / max, System.nanoTime())) checkNow();
        } catch (RuntimeException e) {
            LOG.error("The GraalJS heap guard failed", e);
        }
    }

    /** Kill the biggest allocator now, if there is one. @return The process killed, or {@code null}. */
    @Nullable GraalProcess checkNow() {
        var now = System.nanoTime();
        var sampled = new HashMap<GraalProcess, Long>();
        for (var entry : allocated.entrySet()) {
            var process = threads.get(entry.getKey());
            if (process != null) sampled.merge(process, entry.getValue().sum(now), Long::sum);
        }
        var victim = chooseVictim(sampled, total.sum(now));
        if (victim == null) return null;
        LOG.warn("The heap is short: ending GraalJS process {} of computer {}", victim.pid, victim.machine.name());
        kill(victim);
        return victim;
    }

    /**
     * The process to kill: the biggest allocator in the window, if it allocated at least {@value #MIN_VICTIM_MIB} MiB
     * and the processes together at least {@value #MIN_JS_SHARE_PERCENT}% of {@code total}.
     */
    static <P> @Nullable P chooseVictim(Map<P, Long> sampled, long total) {
        P biggest = null;
        var most = MIN_VICTIM_BYTES - 1;
        var js = 0L;
        for (var entry : sampled.entrySet()) {
            js += entry.getValue();
            if (entry.getValue() > most) {
                most = entry.getValue();
                biggest = entry.getKey();
            }
        }
        if (biggest == null || js * 100 < total * MIN_JS_SHARE_PERCENT) return null;
        return biggest;
    }

    private static void kill(GraalProcess victim) {
        if (victim.pid == Kernel.ROOT) {
            victim.machine.fail(GraalProcess.OUT_OF_MEMORY_MESSAGE);
            victim.machine.close();
        } else {
            victim.machine.kernel().forceKill(victim.pid);
        }
    }

    /** The processes known to the guard (tests). */
    List<GraalProcess> processes() {
        return List.copyOf(threads.values());
    }

    /** Sampled bytes over the last {@link #WINDOW}. */
    static final class Samples {
        private final ArrayDeque<long[]> samples = new ArrayDeque<>();
        private long sum;

        synchronized void add(long now, long bytes) {
            prune(now);
            samples.add(new long[]{ now, bytes });
            sum += bytes;
        }

        synchronized long sum(long now) {
            prune(now);
            return sum;
        }

        private void prune(long now) {
            var oldest = now - WINDOW.toNanos();
            while (!samples.isEmpty() && samples.peekFirst()[0] - oldest < 0) sum -= samples.removeFirst()[1];
        }
    }

    /** When the old generation is short for long enough to kill (with hysteresis after a kill). */
    static final class Pressure {
        private int high;
        private boolean cooling;
        private long lastKill;

        /** Note the usage (percent of the maximum) after the last collection. @return Whether to kill now. */
        synchronized boolean update(long percent, long now) {
            if (cooling) {
                if (percent < RELIEF_PERCENT || now - lastKill >= COOLDOWN.toNanos()) {
                    cooling = false;
                    high = 0;
                } else {
                    return false;
                }
            }
            high = percent >= PRESSURE_PERCENT ? high + 1 : 0;
            if (high < PRESSURE_CHECKS) return false;
            cooling = true;
            lastKill = now;
            high = 0;
            return true;
        }
    }
}
