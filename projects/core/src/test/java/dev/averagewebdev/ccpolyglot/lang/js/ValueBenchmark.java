// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.asm.ApiMethodSupplier;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerBootstrap;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.metrics.MetricsObserver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Phase 19.3a: allocation and time per converted payload, on the two paths that carry "any value": a modem payload
 * (a native parameter that takes any value and is handed back to a script, here {@code bench.echo}) and a message to
 * another process (a structured clone, here {@code internal/kernel.send} to itself and {@code tryReceive}). Each line
 * is per operation, after subtracting the same loop with the payload {@code 0}. Not part of the normal run:
 * {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*ValueBenchmark*' -PnoCoverage --rerun}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class ValueBenchmark {
    public static final class Bench implements IComputerAPI {
        final List<String> lines = Collections.synchronizedList(new ArrayList<>());
        volatile boolean done;

        @Override
        public String[] getNames() {
            return new String[]{ "bench" };
        }

        @ScriptFunction
        public final ScriptValue echo(ScriptValue payload) {
            return payload;
        }

        @ScriptFunction
        public final double alloc() {
            return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getTotalThreadAllocatedBytes();
        }

        @ScriptFunction
        public final double now() {
            return System.nanoTime();
        }

        @ScriptFunction
        public final void report(String line) {
            lines.add(line);
        }

        @ScriptFunction
        public final void done() {
            done = true;
        }
    }

    private static final String PROGRAM = """
        const kernel = require('internal/kernel');
        const bench = require('bench');
        const self = kernel.pid();
        const paths = {
            modem: (payload) => bench.echo(payload),
            emit: (payload) => { kernel.send(self, payload); kernel.tryReceive(); },
        };
        const payloads = {
            small: { type: 'ping', id: 42, from: 7, ok: true, text: 'hello world', at: 1.5 },
            large: { items: Array.from({ length: 1000 }, (_, i) => ({ slot: i, name: 'minecraft:stone', count: 64, damage: 0.5 })) },
            bytes: new Uint8Array(4096),
        };
        function measure(path, payload, runs) {
            for (let i = 0; i < runs; i++) path(payload);
            const a0 = bench.alloc(), t0 = bench.now();
            for (let i = 0; i < runs; i++) path(payload);
            const a1 = bench.alloc(), t1 = bench.now();
            return [(a1 - a0) / runs, (t1 - t0) / runs];
        }
        for (const [pathName, path] of Object.entries(paths)) {
            for (const [name, payload] of Object.entries(payloads)) {
                const runs = name === 'large' ? 300 : 20000;
                const [baseBytes, baseTime] = measure(path, 0, runs);
                const [bytes, time] = measure(path, payload, runs);
                bench.report(`${pathName.padEnd(6)} ${name.padEnd(6)} ${String(Math.round(bytes - baseBytes)).padStart(10)} B/op ${String(Math.round(time - baseTime)).padStart(10)} ns/op`);
            }
        }
        bench.done();
        """;

    @Test
    void payloads() throws Exception {
        var fileSystem = new FileSystem("hdd", new MemoryMount());
        var bench = new Bench();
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
        var kernel = new Kernel();
        var environment = new MachineEnvironment(
            task -> 0, MetricsObserver.discard(), new TimeoutState() {
                @Override
                public void refresh() {
                }
            }, List.of(bench), ApiMethodSupplier.create(List.of()), "bench", fileSystem, () -> {
            }, timers, kernel);
        var machine = new HostMachine(environment, ComputerBootstrap.mountInit(fileSystem, PROGRAM));
        kernel.boot(machine);
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), result.getMessage());
            var deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(5);
            while (!bench.done) {
                if (System.nanoTime() > deadline) throw new AssertionError("Timed out");
                result = machine.handleEvent("cc:js-tick", new Object[0]);
                assertFalse(result.isError(), result.getMessage());
            }
        } finally {
            machine.close();
        }
        System.out.println("ValueBenchmark (per operation, minus the same loop with the payload 0):");
        for (var line : bench.lines) System.out.println("  " + line);
    }
}
