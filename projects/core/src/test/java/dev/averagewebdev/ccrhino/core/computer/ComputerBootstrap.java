// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.computer;

import dev.averagewebdev.ccrhino.api.filesystem.WritableMount;
import dev.averagewebdev.ccrhino.api.scripting.IArguments;
import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.api.scripting.ScriptFunction;
import dev.averagewebdev.ccrhino.core.ComputerContext;
import dev.averagewebdev.ccrhino.core.computer.mainthread.MainThread;
import dev.averagewebdev.ccrhino.core.computer.mainthread.MainThreadConfig;
import dev.averagewebdev.ccrhino.core.engine.GraalJSLoader;
import dev.averagewebdev.ccrhino.core.engine.IMachine;
import dev.averagewebdev.ccrhino.core.engine.MachineEngines;
import dev.averagewebdev.ccrhino.core.engine.MachineEnvironment;
import dev.averagewebdev.ccrhino.core.engine.MachineException;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.terminal.Terminal;
import dev.averagewebdev.ccrhino.test.core.computer.BasicEnvironment;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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
     * The engine the tests that boot a computer run on (Phase 18.7a): GraalJS, or Rhino with
     * {@code -Dcc-rhino.test-engine=rhino} ({@code -PtestEngine=rhino}) until Rhino leaves in 18.7c.
     */
    public static final String ENGINE = System.getProperty("cc-rhino.test-engine", MachineEngines.GRAALJS);

    /**
     * Rhino's minimal bios which runs {@code /test.js} instead of booting the ROM. Like the real bios it first installs the
     * {@code process} and {@code console} globals. Any error thrown by the test (including timeouts) is reported
     * through {@link AssertApi}, and the computer shuts down once the test finishes.
     *
     * <p>Tests of a native module use the global {@code requireInternal(id)}: a {@code require} of a module the test
     * mounts into the ROM ({@link TestRomApi}), as ROM library code requires the native {@code internal/*} modules.
     */
    private static final String TEST_BIOS = """
        require('/rom/lib/internal/globals');
        var assertion = require('assertion');
        globalThis.assert = function (value, message) { return assertion.assert(value, message); };
        globalThis.requireInternal = require('/rom/lib/test/internal');
        try {
            require('/test.js');
            assertion.assert(true);
        } catch (e) {
            assertion.assert(false, e != null && e.message !== undefined ? String(e.message) : String(e));
        }
        require('system').shutdown();
        """;

    /**
     * GraalJS's minimal bios which runs {@code /test.js} (Phase 18.7a): as {@link #TEST_BIOS}, as the root process of
     * a GraalJS computer over GraalJS's build of the ROM. {@code /test.js} is imported, so it may be an ES module with
     * top-level {@code await} (the compiled TypeScript tests), or a CommonJS script (the JS snippets of the Java tests);
     * the test ends when its module (and so every {@code await} at its top level) has settled.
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

    /** Run {@code program} as {@code /test.js} on a computer of {@link #ENGINE}. */
    public static void run(@Language("js") String program, Consumer<Computer> setup, int maxTimes) {
        var mount = new MemoryMount().addFile("test.js", program);
        run(mount, setup, maxTimes);
    }

    public static void run(@Language("js") String program, int maxTimes) {
        run(program, x -> {
        }, maxTimes);
    }

    /**
     * Skip a test whose inline program uses a top-level {@code await}, which Rhino cannot parse (inline JS is not
     * compiled by Babel), when the tests run on Rhino ({@code -PtestEngine=rhino}, removed in 18.7c).
     */
    public static void assumeTopLevelAwait() {
        Assumptions.assumeFalse(MachineEngines.RHINO.equals(ENGINE), "a top-level await: GraalJS only");
    }

    /** Run {@code program} as {@code /test.js} on a Rhino computer, for what only Rhino has (removed in 18.7c). */
    public static void runRhino(@Language("js") String program, Consumer<Computer> setup, int maxTimes) {
        runRhino(new MemoryMount().addFile("test.js", program), setup, maxTimes);
    }

    public static void runRhino(WritableMount mount, Consumer<Computer> setup, int maxTicks) {
        run(mount, setup, maxTicks, MachineEngines.rhinoForTests(), TEST_BIOS);
    }

    /** The machine factory of {@link #ENGINE}. */
    public static IMachine.Factory factory() {
        return MachineEngines.RHINO.equals(ENGINE) ? MachineEngines.rhinoForTests() : MachineEngines.byName(MachineEngines.GRAALJS);
    }

    /**
     * The bios of {@link #runGraal}: as the root process of a GraalJS computer it imports {@code /test.mjs} (an ES
     * module, with GraalJS's build of the ROM mounted at {@code /rom}) and reports whether that failed.
     */
    private static final String GRAAL_TEST_BIOS = """
        'use strict';
        const assertion = require('assertion');
        const system = require('internal/system');
        import('/test.mjs').then(() => {
            assertion.assert(true);
            system.shutdown();
        }, e => {
            try {
                assertion.assert(false, e != null && e.stack !== undefined ? String(e.stack) : String(e));
            } catch (ignored) {
                // The failure is recorded.
            }
            system.shutdown();
        });
        """;

    /** GraalJS's machine running the bios it is given (not its own), over GraalJS's build of the ROM. */
    private static final IMachine.Factory GRAALJS = new IMachine.Factory() {
        @Override
        public IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException {
            return GraalJSLoader.create(environment, bios);
        }

        @Override
        public String romDirectory() {
            return MachineEngines.GRAALJS_ROM;
        }
    };

    /** Run the ES module {@code program} as {@code /test.mjs} on a GraalJS computer, over GraalJS's ROM (Phase 18.4). */
    public static void runGraal(@Language("js") String program, int maxTicks) {
        runGraal(new MemoryMount().addFile("test.mjs", program), maxTicks);
    }

    /** Run {@code /test.mjs} of {@code mount} on a GraalJS computer, over GraalJS's ROM (Phase 18.4). */
    public static void runGraal(WritableMount mount, int maxTicks) {
        run(mount, x -> {
        }, maxTicks, GRAALJS, GRAAL_TEST_BIOS);
    }

    /**
     * The test resources holding {@link #ENGINE}'s build of the TypeScript tests ({@code :core:transpileTestTypeScript}):
     * {@code ts-fixtures-graal} (native ES modules) or {@code ts-fixtures} (CommonJS for Rhino).
     */
    public static String fixtures() {
        return MachineEngines.RHINO.equals(ENGINE) ? "ts-fixtures" : "ts-fixtures-graal";
    }

    /** Run {@code /test.js} of {@code mount} on a computer of {@link #ENGINE}, after {@code setup}. */
    public static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks) {
        if (MachineEngines.RHINO.equals(ENGINE)) {
            runRhino(mount, setup, maxTicks);
        } else {
            run(mount, setup, maxTicks, GRAALJS, GRAAL_SCRIPT_BIOS);
        }
    }

    private static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks, IMachine.Factory factory, String bios) {
        var term = new Terminal(51, 19, true);
        var mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var biosPath = factory.romDirectory() + "/bios.js";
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
        public final void log(IArguments arguments) throws ScriptException {
            LOG.info("[Computer] {}", Arrays.toString(arguments.getAll()));
        }

        @ScriptFunction("assert")
        public final Object[] doAssert(IArguments arguments) throws ScriptException {
            didAssert = true;

            var arg = arguments.get(0);
            if (arg == null || arg == Boolean.FALSE) {
                message = arguments.optString(1, "Assertion failed");
                throw new ScriptException(message);
            }

            return arguments.getAll();
        }
    }
}
