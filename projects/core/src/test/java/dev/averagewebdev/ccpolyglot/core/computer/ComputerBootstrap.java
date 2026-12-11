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
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.terminal.Terminal;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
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
     * The init of {@link #run}, which runs {@code /test.js} instead of the OS, as the root process of the computer:
     * the firmware boots it as the test's {@linkplain #TEST_TARGET boot target}, after {@code /rom/os/init} installed the
     * {@code process} and {@code console} globals. {@code /test.js} is imported, so it may be an ES module with top-level
     * {@code await} (the compiled TypeScript tests), or a CommonJS script (the JS snippets of the Java tests); the test
     * ends when its module (and so every {@code await} at its top level) has settled. Any error thrown by the test
     * (including timeouts) is reported through {@link AssertApi}, and the computer shuts down once the test finishes.
     *
     * <p>Tests of a native module use the global {@code requireInternal(id)}: a {@code require} of a module the test
     * mounts into the ROM ({@link TestRomApi}), as ROM library code requires the native {@code internal/*} modules.
     */
    private static final String SCRIPT_INIT = """
        'use strict';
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

    /** Where the test's init is mounted ({@link TestRomApi}): inside the ROM, so the computer's drive stays the test's. */
    public static final String TEST_INIT = "/rom/test/init.js";

    /** The boot target of the test computers: their init instead of the OS. */
    public static final BootTarget TEST_TARGET = new BootTarget("test", "Test", TEST_INIT);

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
        return HostMachine.FACTORY;
    }

    /**
     * The init of {@link #runGraal} (the resource {@code test-init.js} next to this class): as the root process of a
     * computer it imports {@code /test.mjs} (an ES module, with the ROM mounted at {@code /rom}) and reports whether that
     * failed.
     */
    private static final String GRAAL_TEST_INIT = testInit();

    private static String testInit() {
        try (var stream = ComputerBootstrap.class.getResourceAsStream("test-init.js")) {
            return new String(Objects.requireNonNull(stream, "Missing test-init.js").readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Run the ES module {@code program} as {@code /test.mjs} on a GraalJS computer, over the ROM (Phase 18.4). */
    public static void runGraal(@Language("js") String program, int maxTicks) {
        runGraal(new MemoryMount().addFile("test.mjs", program), maxTicks);
    }

    /** Run {@code /test.mjs} of {@code mount} on a GraalJS computer, over the ROM (Phase 18.4). */
    public static void runGraal(WritableMount mount, int maxTicks) {
        run(mount, x -> {
        }, maxTicks, GRAAL_TEST_INIT);
    }

    /** The test resources holding the compiled TypeScript tests ({@code :core:transpileTestTypeScript}, ES modules). */
    public static String fixtures() {
        return "ts-fixtures";
    }

    /** Run {@code /test.js} of {@code mount} on a computer, after {@code setup}. */
    public static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks) {
        run(mount, setup, maxTicks, SCRIPT_INIT);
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
                }, WARM_UP_SECONDS, SCRIPT_INIT);
                LOG.info("Warmed up in {} ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
            } catch (AssertionError e) {
                // The first test reports what is broken.
                LOG.warn("The warm-up failed", e);
            }
        }
    }

    /** What {@code ComputerExecutor} shows on the terminal when the machine ended with an error. */
    private static final String ERROR_RUNNING = "Error running computer";

    private static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks, String init) {
        warmUp();
        var term = new Terminal(51, 19, true);
        var mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var environment = new BasicEnvironment(mount);
        var context = ComputerContext.builder(environment).mainThreadScheduler(mainThread).machineFactory(factory())
            .bootTarget(TEST_TARGET).defaultOs(TEST_TARGET.id()).build();
        final var computer = new Computer(context, environment, term, 0);

        var api = new AssertApi();
        computer.addApi(api);
        computer.addApi(new TestRomApi(computer, init));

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

            // A computer that ended with an error (the watchdog's "Too long without yielding", a crash of the machine)
            // stopped the test part way through, whatever it asserted before.
            var crashed = !computer.isOn() && term.getLine(0).toString().startsWith(ERROR_RUNNING);
            if (computer.isOn() || !api.didAssert || crashed) {
                var builder = new StringBuilder().append("Did not correctly [");
                if (!api.didAssert) builder.append(" assert");
                if (computer.isOn()) builder.append(" shutdown");
                if (crashed) builder.append(" finish");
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

    /**
     * Mount {@code js} as a test's init at {@value #TEST_INIT}: inside the ROM, so the computer's drive stays the
     * test's. Engine tests start their root with the result.
     */
    public static Kernel.Exec mountInit(FileSystem fileSystem, String js) throws FileSystemException {
        fileSystem.mountRom("test", "rom/test", new MemoryMount().addFile("init.js", js));
        return Kernel.Exec.of(TEST_INIT);
    }

    /** The API that mounts a test's ROM additions and {@code init} at {@value #TEST_INIT} when the computer starts. */
    public static IComputerAPI testRom(Computer computer, String init) {
        return new TestRomApi(computer, init);
    }

    /**
     * Mounts {@code /rom/lib/test/internal.js}, a ROM library module that passes its {@code require} on, and the test's
     * init at {@value #TEST_INIT}.
     */
    private static final class TestRomApi implements IComputerAPI {
        private final Computer computer;
        private final String init;

        TestRomApi(Computer computer, String init) {
            this.computer = computer;
            this.init = init;
        }

        @Override
        public String[] getNames() {
            return new String[0];
        }

        @Override
        public void startup() {
            var mount = new MemoryMount().addFile("internal.js", "module.exports = function (id) { return require(id); };");
            try {
                var fileSystem = computer.getAPIEnvironment().getFileSystem();
                fileSystem.mountRom("test", "rom/lib/test", mount);
                mountInit(fileSystem, init);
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
