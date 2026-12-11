// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PtyAPI;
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
import dev.averagewebdev.ccpolyglot.core.tty.Pipe;
import dev.averagewebdev.ccpolyglot.test.core.apis.BasicApiEnvironment;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Phase 19.3c: time and allocation per pipe write, the two declared overloads ({@code string}, bytes) against the
 * hand-parsed {@code IArguments} form they replaced. Not part of the normal run:
 * {@code CC_POLYGLOT_BENCHMARK=1 tools/gradle-agent.sh :core:test --tests '*PipeWriteBenchmark*' -PnoCoverage --rerun}.
 */
@EnabledIfEnvironmentVariable(named = "CC_POLYGLOT_BENCHMARK", matches = "1")
class PipeWriteBenchmark {
    private static final String PROGRAM = """
        const pty = require('internal/pty');
        const legacy = require('legacy');
        const bench = require('bench');
        const pipe = pty.createPipe(1 << 20);
        const text = 'hello world\\n', bytes = Uint8Array.from(text, (c) => c.charCodeAt(0));
        const cases = {
            declaredText: () => { pipe.write(text); pipe.tryRead(); },
            declaredBytes: () => { pipe.write(bytes); pipe.tryRead(); },
            handParsedText: () => { legacy.write(text); legacy.drain(); },
            handParsedBytes: () => { legacy.write(bytes); legacy.drain(); },
        };
        const runs = 50000;
        for (let round = 0; round < 2; round++) {
            for (const [name, fn] of Object.entries(cases)) {
                for (let i = 0; i < runs; i++) fn();
                const a0 = bench.alloc(), t0 = bench.now();
                for (let i = 0; i < runs; i++) fn();
                const a1 = bench.alloc(), t1 = bench.now();
                if (round === 1) bench.report(`${name.padEnd(16)} ${String(Math.round((a1 - a0) / runs)).padStart(8)} B/op ${String(Math.round((t1 - t0) / runs)).padStart(8)} ns/op`);
            }
        }
        bench.done();
        """;

    /** The pipe write as it was before 19.3c: one method that parses its argument by hand. */
    public static final class Legacy implements IComputerAPI {
        private final Pipe pipe = new Pipe(1 << 20);

        @Override
        public String[] getNames() {
            return new String[]{ "legacy" };
        }

        @ScriptFunction
        public final boolean write(IArguments args) throws ScriptException {
            var data = args.get(0) instanceof ByteBuffer bytes ? StandardCharsets.ISO_8859_1.decode(bytes).toString() : args.getString(0);
            return pipe.write(data);
        }

        @ScriptFunction
        public final @Nullable String drain() {
            return pipe.read().data();
        }
    }

    @Test
    void writes() throws Exception {
        var bench = new ValueBenchmark.Bench();
        var fileSystem = new FileSystem("hdd", new MemoryMount());
        var ptyApi = new PtyAPI(new BasicApiEnvironment(new BasicEnvironment()) {
            @Override
            public void queueEvent(String event, @Nullable Object... args) {
            }
        });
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
            }, List.of(bench, ptyApi, new Legacy()), ApiMethodSupplier.create(List.of()), "bench", fileSystem, () -> {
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
        System.out.println("PipeWriteBenchmark (per write):");
        for (var line : bench.lines) System.out.println("  " + line);
    }
}
