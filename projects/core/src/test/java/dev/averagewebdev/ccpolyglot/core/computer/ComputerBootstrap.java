// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.ComputerContext;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccpolyglot.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccpolyglot.core.computer.MachineEngines;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Helper class to run a program on a computer.
 */
public class ComputerBootstrap {
    private static final Logger LOG = LoggerFactory.getLogger(ComputerBootstrap.class);
    private static final int TPS = 20;
    public static final int MAX_TIME = 10;
    private static final int BOOT_TICKS = TPS * 10;

    /**
     * The minimal bios which runs {@code /test.js} instead of booting the OS, as the root process of a GraalJS computer
     * over GraalJS's build of the ROM. Like the real bios it first installs the {@code process} and {@code console}
     * globals. {@code /test.js} is imported, so it may be an ES module with top-level {@code await} (the compiled
     * TypeScript tests), or a CommonJS script (the JS snippets of the Java tests); the test ends when its module (and so
     * every {@code await} at its top level) has settled. Any error thrown by the test (including timeouts) is reported
     * through {@link AssertApi}, and the computer shuts down once the test finishes.
     *
     * <p>Tests of a native module use the global {@code requireInternal(id)}: a {@code require} of a module the test
     * mounts into the ROM ({@link TestRomApi}), as ROM library code requires the native {@code internal/*} modules.
     */
    private static final String GRAAL_SCRIPT_BIOS = """
        'use strict';
        require('/rom/lib/internal/globals');
        const assertion = require('assertion');
        globalThis.assert = (value, message) => assertion.assert(value, message);
        globalThis.requireInternal = require('/rom/lib/test/internal');
        const system = require('system');
        // No OS ends the boot: the test gets the watchdog's normal budget, not the boot's. It starts on the next tick,
        // as work the root began before endBoot() still counts as the boot.
        require('internal/kernel').endBoot();
        new Promise(resolve => setTimeout(resolve, 0)).then(() => import('/test.js')).then(() => {
            assertion.assert(true);
            system.shutdown();
        }, e => {
            try {
                assertion.assert(false, e != null && e.message !== undefined
                    ? String(e.message) + (typeof e.stack === 'string' ? '\\n' + e.stack : '')
                    : String(e));
            } catch (ignored) {
                // The failure is recorded.
            }
            system.shutdown();
        });
        """;

    /** Run {@code program} as {@code /test.js} on a computer. */
    public static void run(@Language("js") String program, Consumer<Computer> setup, int maxTimes) {
        var mount = new MemoryMount().addFile("test.js", program);
        run(mount, setup, maxTimes);
    }

    public static void run(@Language("js") String program, int maxTimes) {
        run(program, x -> {
        }, maxTimes);
    }

    /** The machine factory of the computers the tests boot. */
    public static IMachine.Factory factory() {
        return MachineEngines.byName(MachineEngines.GRAALJS);
    }

    /**
     * The bios of {@link #runGraal} (the resource {@code test-bios.js} next to this class): as the root process of a
     * GraalJS computer it imports {@code /test.mjs} (an ES module, with GraalJS's build of the ROM mounted at
     * {@code /rom}) and reports whether that failed.
     */
    private static final String GRAAL_TEST_BIOS = testBios();

    private static String testBios() {
        try (var stream = ComputerBootstrap.class.getResourceAsStream("test-bios.js")) {
            return new String(Objects.requireNonNull(stream, "Missing test-bios.js").readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** GraalJS's machine running the bios it is given (not its own), over the ROM. */
    private static final IMachine.Factory GRAALJS = new IMachine.Factory() {
        @Override
        public IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
            return new HostMachine(environment, bios);
        }

        @Override
        public String biosDirectory() {
            return MachineEngines.BIOS_DIRECTORY;
        }
    };

    /** Run the ES module {@code program} as {@code /test.mjs} on a GraalJS computer, over the ROM (Phase 18.4). */
    public static void runGraal(@Language("js") String program, int maxTicks) {
        runGraal(new MemoryMount().addFile("test.mjs", program), maxTicks);
    }

    /** Run {@code /test.mjs} of {@code mount} on a GraalJS computer, over the ROM (Phase 18.4). */
    public static void runGraal(WritableMount mount, int maxTicks) {
        run(mount, x -> {
        }, maxTicks, GRAALJS, GRAAL_TEST_BIOS);
    }

    /** The test resources holding the compiled TypeScript tests ({@code :core:transpileTestTypeScript}, ES modules). */
    public static String fixtures() {
        return "ts-fixtures";
    }

    /** Run {@code /test.js} of {@code mount} on a computer, after {@code setup}. */
    public static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks) {
        run(mount, setup, maxTicks, GRAALJS, GRAAL_SCRIPT_BIOS);
    }

    /** How long the warm-up's computer may take, in seconds (a cold JVM on Windows CI took over 20). */
    private static final int WARM_UP_SECONDS = 120;
    private static volatile boolean warmedUp;

    /**
     * Boot a throwaway computer once per JVM, so that loading Truffle, GraalJS and the ROM's first modules is not
     * counted against the budget of whichever test comes first. Tests that run a computer under a preemptive timeout
     * call it before that timeout starts.
     */
    public static void warmUp() {
        if (warmedUp) return;
        synchronized (ComputerBootstrap.class) {
            if (warmedUp) return;
            warmedUp = true;
            var start = System.nanoTime();
            try {
                run(new MemoryMount().addFile("test.js", "export {};"), x -> {
                }, WARM_UP_SECONDS, GRAALJS, GRAAL_SCRIPT_BIOS);
                LOG.info("Warmed up in {} ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            } catch (AssertionError e) {
                // The first test reports what is broken.
                LOG.warn("The warm-up failed", e);
            }
        }
    }

    private static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks, IMachine.Factory factory, String bios) {
        warmUp();
        var term = new Terminal(51, 19, true);
        var mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var biosPath = factory.biosDirectory() + "/bios.js";
        var environment = new BasicEnvironment(mount) {
            @Override
            public InputStream createResourceFile(String domain, String subPath) {
                if (subPath.equals(biosPath)) return new ByteArrayInputStream(bios.getBytes(StandardCharsets.UTF_8));
                return super.createResourceFile(domain, subPath);
            }
        };
        var context = ComputerContext.builder(environment).mainThreadScheduler(mainThread).machineFactory(factory).build();
        final var computer = new Computer(context, environment, term, 0);

        var api = new AssertApi();
        computer.addApi(api);
        computer.addApi(new TestRomApi(computer));

        setup.accept(computer);

        var failed = false;
        try {
            computer.turnOn();
            var everOn = false;

            for (var tick = 0; tick < TPS * maxTicks; tick++) {
                var start = System.currentTimeMillis();

                computer.tick();
                mainThread.tick();

                if (api.message != null) {
                    LOG.debug("Shutting down due to error");
                    computer.shutdown();
                    Assertions.fail(api.message);
                    return;
                }

                var remaining = (1000 / TPS) - (System.currentTimeMillis() - start);
                if (remaining > 0) Thread.sleep(remaining);

                // Break if the computer was once on, and is now off.
                everOn |= computer.isOn();
                // Booting a JS machine on a cold JVM (first test on CI) can take well over a second, so give it time to
                // turn on before treating "off" as finished.
                if ((everOn || tick > BOOT_TICKS) && !computer.isOn()) break;
            }

            // The computer may report a failure and shut down between two checks of the loop above.
            if (api.message != null) {
                computer.shutdown();
                Assertions.fail(api.message);
                return;
            }

            if (computer.isOn() || !api.didAssert) {
                var builder = new StringBuilder().append("Did not correctly [");
                if (!api.didAssert) builder.append(" assert");
                if (computer.isOn()) builder.append(" shutdown");
                builder.append(" ]\n");

                for (var line = 0; line < 19; line++) {
                    builder.append(String.format("%2d | %" + term.getWidth() + "s |\n", line + 1, term.getLine(line)));
                }

                computer.shutdown();
                Assertions.fail(builder.toString());
            }
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (AssertionError e) {
            failed = true;
            throw e;
        } finally {
            try {
                // A computer that was still running (a failed test) may take longer to stop; its failure is the one to
                // report.
                context.ensureClosed(1, TimeUnit.SECONDS);
            } catch (IllegalStateException e) {
                if (!failed) throw e;
                LOG.warn("The computer did not stop after the failed test", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Mounts {@code /rom/lib/test/internal.js}, a ROM library module that passes its {@code require} on. */
    private static final class TestRomApi implements IComputerAPI {
        private final Computer computer;

        TestRomApi(Computer computer) {
            this.computer = computer;
        }

        @Override
        public String[] getNames() {
            return new String[0];
        }

        @Override
        public void startup() {
            var mount = new MemoryMount().addFile("internal.js", "module.exports = function (id) { return require(id); };");
            try {
                computer.getAPIEnvironment().getFileSystem().mountRom("test", "rom/lib/test", mount);
            } catch (FileSystemException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    public static class AssertApi implements IComputerAPI {
        // Written on the computer thread, read by the test loop.
        volatile boolean didAssert;
        volatile @Nullable String message;

        @Override
        public String[] getNames() {
            return new String[]{ "assertion" };
        }

        @ScriptFunction
        public final void log(Object... values) {
            LOG.info("[Computer] {}", Arrays.toString(values));
        }

        @ScriptFunction("assert")
        public final void doAssert(Object value, Object... message) throws ScriptException {
            didAssert = true;

            if (value == null || value == Boolean.FALSE) {
                this.message = message.length > 0 && message[0] instanceof String text ? text : "Assertion failed";
                throw new ScriptException(this.message);
            }
        }
    }
}
