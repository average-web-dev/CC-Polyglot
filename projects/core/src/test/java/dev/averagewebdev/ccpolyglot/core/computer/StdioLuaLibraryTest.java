// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.core.apis.FakeSpeaker;
import dev.averagewebdev.ccpolyglot.core.apis.PeripheralAPITest;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The Lua ROM libraries (20.L), exercised by the Lua programs under {@code src/test/lua/stdio/}, the twins of
 * {@link StdioLibraryTest}'s TypeScript programs (Q31). Each runs as {@code /test.lua} next to {@code /prelude.lua}, a
 * child of a JS runner on a real computer with the ROM mounted; it fails when the program ends with another code
 * than 0, with what it wrote.
 */
class StdioLuaLibraryTest {
    private static final int MAX_SECONDS = 20;

    private static final String RUNNER = """
        import { spawnSync } from 'child_process';
        const result = spawnSync('/test.lua', [], { stdio: 'pipe' });
        if (result.status !== 0) {
            throw new Error(`test.lua ended with ${result.status ?? result.signal}\\n${result.stdout}${result.stderr}`);
        }
        """;

    /**
     * The runner of tests that need the OS's device registry (/dev): the root process names the devices and follows
     * attaches, so it waits for test.lua without blocking (a top-level await, which the test's init waits for).
     */
    private static final String DEVICES_RUNNER = """
        import { spawn } from 'child_process';
        require('/rom/lib/internal/devices').start();
        const child = spawn('/test.lua', [], { stdio: 'pipe' });
        let output = '';
        child.stdout.on('data', (data) => { output += data; });
        child.stderr.on('data', (data) => { output += data; });
        // The test's init waits for this module: it ends once test.lua ended.
        await new Promise((resolve, reject) => child.on('close', (code, signal) => {
            if (code === 0) resolve(undefined);
            else reject(new Error(`test.lua ended with ${code ?? signal}\n${output}`));
        }));
        """;

    /** The runner of the service tests: the root process is the service manager, so it waits for test.lua without blocking. */
    private static final String SERVICES_RUNNER = """
        import { spawn } from 'child_process';
        require('/rom/lib/internal/services').startManager();
        const child = spawn('/test.lua', [], { stdio: 'pipe' });
        let output = '';
        child.stdout.on('data', (data) => { output += data; });
        child.stderr.on('data', (data) => { output += data; });
        // The test's init waits for this module: it ends once test.lua ended.
        await new Promise((resolve, reject) => child.on('close', (code, signal) => {
            if (code === 0) resolve(undefined);
            else reject(new Error(`test.lua ended with ${code ?? signal}\n${output}`));
        }));
        """;

    private static String resource(String name) {
        try (var stream = StdioLuaLibraryTest.class.getClassLoader().getResourceAsStream("lua-fixtures/stdio/" + name)) {
            return new String(Objects.requireNonNull(stream, name).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void run(String name) {
        run(name, RUNNER, x -> {
        });
    }

    private static void run(String name, String runner, Consumer<Computer> setup) {
        var mount = new MemoryMount()
            .addFile("test.js", runner)
            .addFile("prelude.lua", resource("prelude.lua"))
            .addFile("test.lua", resource(name));
        ComputerBootstrap.run(mount, setup, MAX_SECONDS);
    }

    @Test
    void path() {
        run("path.lua");
    }

    @Test
    void env() {
        run("env.lua");
    }

    @Test
    void os() {
        run("os.lua");
    }

    @Test
    void system() {
        run("system.lua");
    }

    /** With a read-only disk at {@code /disk}, as a write-protected floppy is. */
    @Test
    void fs() {
        run("fs.lua", RUNNER, x -> x.addApi(new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[0];
            }

            @Override
            public void startup() {
                try {
                    x.getAPIEnvironment().getFileSystem().mount("disk", "disk", new MemoryMount().addFile("song.txt", "la"));
                } catch (FileSystemException e) {
                    throw new IllegalStateException(e);
                }
            }
        }));
    }

    @Test
    void events() {
        run("events.lua");
    }

    @Test
    void timer() {
        run("timer.lua");
    }

    @Test
    void process() {
        run("process.lua");
    }

    @Test
    void util() {
        run("util.lua");
    }

    @Test
    void command() {
        run("command.lua");
    }

    @Test
    void tty() {
        run("tty.lua");
    }

    @Test
    void term() {
        run("term.lua");
    }

    @Test
    void readline() {
        run("readline.lua");
    }

    @Test
    void childProcess() {
        run("child_process.lua");
    }

    /** The twin of StdioLibraryTest.net: hostnames, dns, dgram (also to a JS program), rednet and GPS over the loopback. */
    @Test
    void net() {
        run("net.lua");
    }

    /** The twin of StdioLibraryTest.netModems: modems (FakeModem), distances, foreign modems, reopening, full channels. */
    @Test
    void netModems() {
        run("net-modem.lua", DEVICES_RUNNER, x -> {
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new FakeModem(true));
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeModem(false));
        });
    }

    /** The twin of StdioLibraryTest.services: Lua's service client and Lua services under the JS manager. */
    @Test
    void services() {
        run("services.lua", SERVICES_RUNNER, x -> {
        });
    }

    /** The twin of StdioLibraryTest.config, with the JS config program and a JS listener. */
    @Test
    void config() {
        run("config.lua");
    }

    /** The twin of StdioLibraryTest.storage, with a JS process racing a Lua one for the same files. */
    @Test
    void storage() {
        run("storage.lua");
    }

    /** Lua's json: the mapping between JSON and tables (the grammar is JsonTest's). */
    @Test
    void json() {
        run("json.lua");
    }

    @Test
    void encoding() {
        run("encoding.lua");
    }

    @Test
    void url() {
        run("url.lua");
    }

    @Test
    void color() {
        run("color.lua");
    }

    @Test
    void geometry() {
        run("geometry.lua");
    }

    @Test
    void snbt() {
        run("snbt.lua");
    }

    @Test
    void image() {
        run("image.lua");
    }

    @Test
    void canvas() {
        run("canvas.lua");
    }

    /** The twin of StdioLibraryTest.audio: two fake speakers, a disk drive as a device that is no speaker. */
    @Test
    void audio() {
        run("audio.lua", RUNNER, x -> {
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeSpeaker(20));
            x.getEnvironment().setPeripheral(ComputerSide.RIGHT, new FakeSpeaker(60));
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new PeripheralAPITest.Hub());
        });
    }

    /** The twin of the redstone part of StdioLibraryTest (bundled cables), with rs and the screen's consoles. */
    @Test
    void redstone() {
        run("redstone.lua");
    }

    /** The twin of the peripheral part of StdioLibraryTest, with a device whose slots count from 1 in Lua. */
    @Test
    void peripheral() {
        run("peripheral.lua", DEVICES_RUNNER, x -> {
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new PeripheralAPITest.Hub());
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new PeripheralAPITest.Thing("left"));
            x.getEnvironment().setPeripheral(ComputerSide.BOTTOM, new Slots());
        });
    }

    /** A device with positions: slots count from 0 in Java and JS, from 1 in Lua. */
    public static final class Slots implements IPeripheral {
        @ScriptFunction
        public final String item(@Index int slot) {
            return "item in " + slot;
        }

        @ScriptFunction
        public final @Index int lastSlot() {
            return 8;
        }

        @Override
        public String getType() {
            return "slots";
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return this == other;
        }
    }
}
