// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.apis.SystemAPI;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.test.core.apis.BasicApiEnvironment;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The engine side of the JS timers (#45) and of the keep-alive used for shell jobs (#46): the {@code internal/loop}
 * module.
 *
 * <p>The test plays the computer: it owns the timers and the event queue.
 * {@link #gameTick()} advances the clock, queues the events of expired timers — in <em>reverse</em> id order, as CC
 * gives no ordering guarantee for timers expiring in the same tick — and delivers everything.
 */
class GraalJSTimersTest {
    private static final String PRELUDE = """
        var loop = require('internal/loop');
        var system = require('internal/system');
        var events = require('internal/events');
        var probe = require('probe');
        var clock = require('clock');
        function at(label) { probe.record(label + '@' + clock.now()); }
        """;

    private final GraalJSMachineBuilder.Recorder rec = new GraalJSMachineBuilder.Recorder();
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();
    /** id → due tick. */
    private final Map<Integer, Long> timers = new HashMap<>();
    private int nextTimer = 0;
    private long now = 0;
    private @Nullable IMachine machine;

    private final MachineTimers clock = new MachineTimers() {
        @Override
        public Started start(long ticks) {
            var id = nextTimer++;
            timers.put(id, now + ticks);
            return new Started(id, now + ticks);
        }

        @Override
        public void cancel(int id) {
            timers.remove(id);
        }
    };

    private final SystemAPI system = new SystemAPI(new BasicApiEnvironment(new BasicEnvironment()) {
        @Override
        public int startTimer(long ticks) {
            return clock.start(ticks).id();
        }

        @Override
        public void cancelTimer(int id) {
            clock.cancel(id);
        }

        @Override
        public void queueEvent(String event, @Nullable Object... args) {
            queue.add(event(event, args));
        }
    });

    private void boot(String bios) throws Exception {
        machine = new GraalJSMachineBuilder()
            .api(system)
            .api(rec, rec.methods())
            .api("clock", Map.<String, ApiMethod>of("now", (target, context, args) -> MethodResult.of(now)))
            .timers(clock)
            .scheduleTick(() -> queue.add(event("cc:js-tick")))
            .bios(PRELUDE + bios)
            .build();
        deliver(null);
        drain();
    }

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private static Object[] event(String name, @Nullable Object... args) {
        var event = new Object[1 + (args == null ? 0 : args.length)];
        event[0] = name;
        if (args != null) System.arraycopy(args, 0, event, 1, args.length);
        return event;
    }

    private void deliver(@Nullable String name, Object... args) {
        var machine = Objects.requireNonNull(this.machine);
        var result = machine.handleEvent(name, args);
        assertFalse(result.isError(), () -> name + " failed: " + result.getMessage());
    }

    private void drain() {
        for (var i = 0; !queue.isEmpty(); i++) {
            if (i > 100_000) fail("the event loop never goes idle");
            var event = queue.poll();
            deliver((String) event[0], Arrays.copyOfRange(event, 1, event.length));
        }
    }

    /** Advance the clock by one game tick, fire expired timers (in reverse id order) and deliver every queued event. */
    private void gameTick() {
        now++;
        var expired = new ArrayList<Integer>();
        for (var timer : timers.entrySet()) if (timer.getValue() <= now) expired.add(timer.getKey());
        expired.sort(Comparator.reverseOrder());
        for (var id : expired) {
            timers.remove(id);
            queue.add(event("timer", id));
        }
        drain();
    }

    private void gameTicks(int count) {
        for (var i = 0; i < count; i++) gameTick();
    }

    @Test
    void timers_fire_in_due_time_then_creation_order() throws Exception {
        boot("""
            loop.schedule(function () { at('c3'); }, 3, false, true);
            loop.schedule(function () { at('a1'); }, 1, false, true);
            loop.schedule(function () { at('b3'); }, 3, false, true);
            loop.schedule(function () { at('d1'); }, 1, false, true);
            loop.schedule(function () { at('min'); }, 0, false, true);
            """);
        assertEquals(List.of(), rec.values, "timers never run synchronously");
        gameTick();
        assertEquals(List.of("a1@1", "d1@1", "min@1"), rec.values);
        gameTicks(2);
        assertEquals(List.of("a1@1", "d1@1", "min@1", "c3@3", "b3@3"), rec.values);
        assertTrue(timers.isEmpty(), "no CC timers left behind");
    }

    @Test
    void cancel_and_intervals() throws Exception {
        boot("""
            var n = 0, later;
            var interval = loop.schedule(function () {
                at('tick' + (++n));
                if (n === 3) loop.cancel(interval);
            }, 2, true, true);
            // Cancelled by a timer that runs before it, in the same tick.
            loop.schedule(function () { at('first'); loop.cancel(later); }, 1, false, true);
            later = loop.schedule(function () { at('cancelled'); }, 1, false, true);
            var gone = loop.schedule(function () { at('gone'); }, 1, false, true);
            probe.record('cancel ' + loop.cancel(gone) + ' ' + loop.cancel(gone));
            """);
        gameTicks(10);
        assertEquals(List.of("cancel true false", "first@1", "tick1@2", "tick2@4", "tick3@6"), rec.values);
        assertTrue(timers.isEmpty(), "no CC timers left behind");
    }

    @Test
    void refresh_restarts_the_countdown() throws Exception {
        boot("""
            var t = loop.schedule(function () { at('fired'); }, 3, false, true);
            loop.schedule(function () { probe.record('refresh ' + loop.refresh(t)); }, 2, false, true);
            """);
        gameTicks(10);
        assertEquals(List.of("refresh true", "fired@5"), rec.values);
    }

    @Test
    void many_timers() throws Exception {
        boot("""
            var fired = 0;
            for (var i = 0; i < 20000; i++) loop.schedule(function () { fired++; }, 1 + (i % 50), false, true);
            loop.schedule(function () { probe.record(fired); }, 51, false, true);
            """);
        var start = System.nanoTime();
        gameTicks(51);
        assertEquals(1, rec.values.size());
        assertEquals(20000, ((Number) rec.values.get(0)).intValue());
        var millis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(millis < 20_000, "20000 timers took " + millis + "ms");
    }

}
