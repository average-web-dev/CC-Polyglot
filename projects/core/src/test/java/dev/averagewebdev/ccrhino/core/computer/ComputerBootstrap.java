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
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
import dev.averagewebdev.ccrhino.core.filesystem.MemoryMount;
import dev.averagewebdev.ccrhino.core.terminal.Terminal;
import dev.averagewebdev.ccrhino.test.core.computer.BasicEnvironment;
import org.intellij.lang.annotations.Language;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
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
     * A minimal bios which runs {@code /test.js} instead of booting the ROM. Like the real bios it first installs the
     * {@code process} and {@code console} globals. Any error thrown by the test (including timeouts) is reported
     * through {@link AssertApi}, and the computer shuts down once the test finishes.
     *
     * <p>Only ROM library code may require the native {@code internal/*} modules (#78), so tests of a native module
     * use the global {@code requireInternal(id)}: a {@code require} of a module the test mounts into the ROM
     * ({@link TestRomApi}).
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

    public static void run(@Language("js") String program, Consumer<Computer> setup, int maxTimes) {
        var mount = new MemoryMount().addFile("test.js", program);
        run(mount, setup, maxTimes);
    }

    public static void run(@Language("js") String program, int maxTimes) {
        run(program, x -> {
        }, maxTimes);
    }

    public static void run(WritableMount mount, Consumer<Computer> setup, int maxTicks) {
        var term = new Terminal(51, 19, true);
        var mainThread = new MainThread(new MainThreadConfig.Basic(Integer.MAX_VALUE, Integer.MAX_VALUE));
        var environment = new BasicEnvironment(mount) {
            @Override
            public InputStream createResourceFile(String domain, String subPath) {
                if (subPath.equals("js/bios.js")) return new ByteArrayInputStream(TEST_BIOS.getBytes(StandardCharsets.UTF_8));
                return super.createResourceFile(domain, subPath);
            }
        };
        var context = ComputerContext.builder(environment).mainThreadScheduler(mainThread).build();
        final var computer = new Computer(context, environment, term, 0);

        var api = new AssertApi();
        computer.addApi(api);
        computer.addApi(new TestRomApi(computer));

        setup.accept(computer);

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
        } finally {
            try {
                context.ensureClosed(1, TimeUnit.SECONDS);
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
