// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.core.apis.FSAPI;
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
import dev.averagewebdev.ccpolyglot.test.core.apis.BasicApiEnvironment;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Phase 19.3b: time and allocation per {@code internal/fs} call, blocking and promise forms, to compare the hand-parsed
 * arguments with the declared signatures. Not part of the normal run:
 * {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*FsCallBenchmark*' -PnoCoverage --rerun}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class FsCallBenchmark {
    // The blocking forms are `fooSync` before 19.3b and `foo` after it.
    private static final String PROGRAM = """
        const fs = require('internal/fs');
        const fsp = require('internal/fs/promises');
        const bench = require('bench');
        const sync = (name) => fs[name + 'Sync'] ?? fs[name];
        const existsSync = sync('exists'), statSync = sync('stat'), readFileSync = sync('readFile');
        const writeFileSync = sync('writeFile'), readdirSync = sync('readdir');
        writeFileSync('/f.txt', 'hello world');
        const cases = {
            existsSync: () => existsSync('/f.txt'),
            statSync: () => statSync('/f.txt'),
            readFileUtf8: () => readFileSync('/f.txt', 'utf8'),
            readFileOptions: () => readFileSync('/f.txt', { encoding: 'utf8' }),
            writeFileSync: () => writeFileSync('/g.txt', 'hello'),
            readdirSync: () => readdirSync('/'),
        };
        const asyncCases = {
            promiseReadFile: () => fsp.readFile('/f.txt', 'utf8'),
            promiseStat: () => fsp.stat('/f.txt'),
        };
        function report(name, a0, t0, runs) {
            const a1 = bench.alloc(), t1 = bench.now();
            bench.report(`${name.padEnd(16)} ${String(Math.round((a1 - a0) / runs)).padStart(8)} B/op ${String(Math.round((t1 - t0) / runs)).padStart(8)} ns/op`);
        }
        (async () => {
            const runs = 20000;
            for (const [name, fn] of Object.entries(cases)) {
                for (let i = 0; i < runs; i++) fn();
                const a0 = bench.alloc(), t0 = bench.now();
                for (let i = 0; i < runs; i++) fn();
                report(name, a0, t0, runs);
            }
            for (const [name, fn] of Object.entries(asyncCases)) {
                for (let i = 0; i < runs; i++) await fn();
                const a0 = bench.alloc(), t0 = bench.now();
                for (let i = 0; i < runs; i++) await fn();
                report(name, a0, t0, runs);
            }
            bench.done();
        })();
        """;

    @Test
    void calls() throws Exception {
        var bench = new ValueBenchmark.Bench();
        var fileSystem = new FileSystem("hdd", new MemoryMount());
        var fsApi = new FSAPI(new BasicApiEnvironment(new BasicEnvironment()) {
            @Override
            public FileSystem getFileSystem() {
                return fileSystem;
            }

            @Override
            public void queueEvent(String event, @Nullable Object... args) {
            }
        });
        fsApi.startup();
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
            }, List.of(bench, fsApi), ApiMethodSupplier.create(List.of()), "bench", fileSystem, () -> {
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
        System.out.println("FsCallBenchmark (per call):");
        for (var line : bench.lines) System.out.println("  " + line);
    }
}
