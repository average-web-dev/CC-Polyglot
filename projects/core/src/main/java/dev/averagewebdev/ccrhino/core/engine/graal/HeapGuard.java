// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingStream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.management.NotificationEmitter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryNotificationInfo;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * A best-effort guard against GraalJS processes filling the heap (#19; decided by the user instead of a hard heap
 * limit, which GraalJS only has in its enterprise isolates). One per JVM, started with the first GraalJS process.
 * <p>
 * JFR's throttled {@code jdk.ObjectAllocationSample} events are summed per process thread. When the old generation is
 * still above {@value #THRESHOLD_PERCENT}% of its maximum after a collection (the pool's collection-usage threshold),
 * the guard checks, at most every {@link #MIN_INTERVAL}: the process with the most sampled allocation since the last
 * check (at least {@value #MIN_VICTIM_MIB} MiB) is killed like {@code SIGKILL}; without one, the process that has held
 * its computer's permit longest. Killing the root process stops its computer.
 * <p>
 * Allocation is not retention: a process that churns through garbage can be picked instead of the one that leaks.
 * Without JFR (or a pool with a collection-usage threshold) the guard is off; that is logged.
 */
final class HeapGuard {
    private static final Logger LOG = LoggerFactory.getLogger(HeapGuard.class);

    static final int THRESHOLD_PERCENT = 60;
    static final Duration MIN_INTERVAL = Duration.ofSeconds(2);
    static final long MIN_VICTIM_MIB = 16;
    private static final long MIN_VICTIM_BYTES = MIN_VICTIM_MIB * 1024 * 1024;

    private static final HeapGuard INSTANCE = new HeapGuard();

    /** The live process threads (by thread id) and what they allocated since the last check. */
    private final Map<Long, GraalProcess> threads = new ConcurrentHashMap<>();
    private final Map<Long, LongAdder> allocated = new ConcurrentHashMap<>();
    private volatile boolean started;
    private volatile boolean enabled;
    private volatile long lastCheck;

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

    /** Count {@code bytes} of sampled allocation for a thread (JFR, or a test). */
    void sampled(long threadId, long bytes) {
        if (!threads.containsKey(threadId)) return;
        allocated.computeIfAbsent(threadId, id -> new LongAdder()).add(bytes);
    }

    private void start() {
        if (started) return;
        synchronized (this) {
            if (started) return;
            started = true;
            enabled = startThreshold() && startRecording();
            if (enabled) {
                LOG.info("GraalJS heap guard on: old generation above {}% after a collection kills the biggest allocator", THRESHOLD_PERCENT);
            } else {
                LOG.warn("GraalJS heap guard off: no JFR allocation sampling or no memory pool with a collection-usage threshold");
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

    private boolean startThreshold() {
        MemoryPoolMXBean old = null;
        for (var pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != MemoryType.HEAP || !pool.isCollectionUsageThresholdSupported()) continue;
            var max = pool.getUsage().getMax();
            if (max <= 0) continue;
            var name = pool.getName().toLowerCase(java.util.Locale.ROOT);
            if (name.contains("old") || name.contains("tenured")) {
                old = pool;
                break;
            }
            if (old == null || max > old.getUsage().getMax()) old = pool;
        }
        if (old == null) return false;
        old.setCollectionUsageThreshold(old.getUsage().getMax() * THRESHOLD_PERCENT / 100);
        if (!(ManagementFactory.getMemoryMXBean() instanceof NotificationEmitter emitter)) return false;
        emitter.addNotificationListener((notification, handback) -> {
            if (MemoryNotificationInfo.MEMORY_COLLECTION_THRESHOLD_EXCEEDED.equals(notification.getType())) check();
        }, null, null);
        return true;
    }

    /** The heap is short: kill one process (at most every {@link #MIN_INTERVAL}). */
    void check() {
        var now = System.nanoTime();
        synchronized (this) {
            if (lastCheck != 0 && now - lastCheck < MIN_INTERVAL.toNanos()) return;
            lastCheck = now;
        }
        checkNow();
    }

    /** Kill one process now. @return The process killed, or {@code null}. */
    @Nullable GraalProcess checkNow() {
        var sampled = new HashMap<GraalProcess, Long>();
        for (var entry : allocated.entrySet()) {
            var process = threads.get(entry.getKey());
            if (process != null) sampled.merge(process, entry.getValue().sumThenReset(), Long::sum);
        }
        var holders = new java.util.ArrayList<Holder<GraalProcess>>();
        for (var process : threads.values()) {
            var hold = process.machine.kernel().permit().hold();
            if (hold.pid() == process.pid) holders.add(new Holder<>(process, hold.since()));
        }
        var victim = chooseVictim(sampled, holders);
        if (victim == null) return null;
        LOG.warn("The heap is short: ending GraalJS process {} of computer {}", victim.pid, victim.machine.name());
        kill(victim);
        return victim;
    }

    /** A process holding its computer's permit since {@code since} ({@link System#nanoTime()}). */
    record Holder<P>(P process, long since) {
    }

    /** The process to kill: the biggest sampled allocator (at least {@value #MIN_VICTIM_MIB} MiB), else the longest holder. */
    static <P> @Nullable P chooseVictim(Map<P, Long> sampled, Collection<Holder<P>> holders) {
        P biggest = null;
        var most = MIN_VICTIM_BYTES - 1;
        for (var entry : sampled.entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                biggest = entry.getKey();
            }
        }
        if (biggest != null) return biggest;
        Holder<P> longest = null;
        for (var holder : holders) {
            if (longest == null || holder.since() - longest.since() < 0) longest = holder;
        }
        return longest == null ? null : longest.process();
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
}
