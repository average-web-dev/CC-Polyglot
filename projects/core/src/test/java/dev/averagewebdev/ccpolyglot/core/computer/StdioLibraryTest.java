// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.core.apis.FakeDrive;
import dev.averagewebdev.ccpolyglot.core.apis.FakeSpeaker;
import dev.averagewebdev.ccpolyglot.core.apis.PeripheralAPITest;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The Node-style ROM modules {@code util}, {@code console}, {@code process}, {@code readline},
 * {@code readline/promises} (#34), {@code timers} and {@code timers/promises} (#45), exercised by the TypeScript
 * programs under {@code src/test/ts/stdio/} on a real computer with the ROM mounted; also the shape of every ROM
 * module and the ES module interop (#49). Readline runs against fake streams, so line editing can be driven with VT
 * input.
 * <p>
 * The programs are compiled by {@code :core:transpileTestTypeScript}; the build of the test engine
 * ({@link ComputerBootstrap#ENGINE}, GraalJS since Phase 18.7a) runs as the root process of a computer. Each one runs as
 * {@code /test.js}, next to the shared helpers in {@code /prelude.js}; it may {@code await} at its top level.
 */
class StdioLibraryTest {
    private static final int MAX_SECONDS = 20;

    private static String resource(String name) {
        try (var stream = StdioLibraryTest.class.getClassLoader().getResourceAsStream(ComputerBootstrap.fixtures() + "/stdio/" + name)) {
            return new String(Objects.requireNonNull(stream, name).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void run(String name, String... modules) {
        run(name, x -> {
        }, modules);
    }

    private static void run(String name, Consumer<Computer> setup, String... modules) {
        var mount = new MemoryMount()
            .addFile("prelude.js", resource("prelude.js"))
            .addFile("test.js", resource(name));
        for (var module : modules) mount.addFile(module, resource(module));
        ComputerBootstrap.run(mount, setup, MAX_SECONDS);
    }

    @Test
    void util() {
        run("util.js");
    }

    /** util aligned with Node (17.27a), util.parseArgs and util.defineCommand (#79). */
    @Test
    void command() {
        run("command.js");
    }

    @Test
    void console() {
        run("console.js");
    }

    @Test
    void process() {
        run("process.js");
    }

    @Test
    void readline() {
        run("readline.js");
    }

    @Test
    void timers() {
        run("timers.js");
    }

    /** The tty module and Term on virtual TTYs. */
    @Test
    void tty() {
        run("tty.js");
    }

    /** child_process and os.run: programs as jobs with their own TTY, argv, directory and exit code. */
    @Test
    void childProcess() {
        run("child_process.js");
    }

    /** The ROM's Node-style errors and argument validators. */
    @Test
    void errors() {
        run("errors.js");
    }

    /** The geometry module: points and vectors. */
    @Test
    void geometry() {
        run("geometry.js");
    }

    /** The color module: RGB colors. */
    @Test
    void color() {
        run("color.js");
    }

    /** The process table, signals, ps and kill (#60). */
    @Test
    void processes() {
        run("processes.js");
    }

    /** Job stdio as pipes, signals, process groups, stop / continue, per-job environments (#68). */
    @Test
    void jobs() {
        run("jobs.js");
    }

    /** The kernel (Phase 18.1): internal/kernel, and events between processes as structured clones. */
    @Test
    void kernel() {
        run("kernel.js");
    }

    /** Services: units, the service module, restart policies, logs, systemctl (#68). */
    @Test
    void services() {
        run("services.js");
    }

    /** The small programs in /rom/lang/js/os/bin (#7). */
    @Test
    void programs() {
        run("programs.js");
    }

    /** The programs of turtles, pocket and command computers on a standard computer (M6). */
    @Test
    void devicePrograms() {
        run("devices.js");
    }

    /** The config module and program, and the keys the ROM defines (#69). */
    @Test
    void config() {
        run("config.js");
    }

    /** dgram, dns, rednet, hostname and the GPS arithmetic on one computer (M5, #70). */
    @Test
    void net() {
        run("net.js");
    }

    /** The network layer with modems: async code, hostnames, distances, foreign modems, closed channels (M5). */
    @Test
    void netModems() {
        run("net-modem.js", x -> {
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new FakeModem(true));
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeModem(false));
        });
    }

    /** The peripheral module: devices by id, side or /dev path (#61). */
    @Test
    void peripheral() {
        run("peripheral.js", x -> {
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new PeripheralAPITest.Hub());
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new PeripheralAPITest.Thing("left"));
        });
    }

    /** audio/dfpwm, the audio module and the global Audio on two fake speakers (M9). */
    @Test
    void audio() {
        run("audio.js", x -> {
            x.getEnvironment().setPeripheral(ComputerSide.LEFT, new FakeSpeaker(20));
            x.getEnvironment().setPeripheral(ComputerSide.RIGHT, new FakeSpeaker(60));
            x.getEnvironment().setPeripheral(ComputerSide.TOP, new FakeDrive("C418 - far"));
            x.getEnvironment().setPeripheral(ComputerSide.BOTTOM, new FakeDrive(null));
            x.getEnvironment().setPeripheral(ComputerSide.FRONT, new FakeDrive("Other disc"));
        });
    }

    /** The image module: .nfp / .nft and drawing on a Term. */
    @Test
    void image() {
        run("image.js");
    }

    /** Bundled cables in the redstone module: channels as dyes. */
    @Test
    void redstone() {
        run("redstone.js");
    }

    /** The vi editor, driven without a terminal. */
    @Test
    void vi() {
        run("vi.js");
    }

    /** The syntax highlighter of vi and edit. */
    @Test
    void syntax() {
        run("syntax.js");
    }

    /** system.gameDate and the programs showing the world's time (#63), on day 3 at 18:30. */
    @Test
    void gameDate() {
        run("game-date.js", x -> ((BasicEnvironment) x.getEnvironment().getComputerEnvironment()).setWorldTime(3, 18.5));
    }

    /**
     * man's pages come from the current language only (19.0b): a program's from its language, modules' from the main
     * language, topics from MANPATH, also for {@code -k}; with a second language {@code lua} and a language-free page
     * mounted into the ROM.
     */
    @Test
    void man() {
        run("man.js", x -> x.addApi(new IComputerAPI() {
            @Override
            public String[] getNames() {
                return new String[0];
            }

            @Override
            public void startup() {
                var lua = new MemoryMount()
                    .addFile("bin/hello.js", "")
                    .addFile("man/hello.md", "# hello\n\nGreets in Lua.\n")
                    .addFile("man/ls.md", "# ls\n\nLua's ls.\n")
                    .addFile("man/lib/fs.md", "# fs\n\nFiles and directories, Lua's file system.\n");
                var topics = new MemoryMount().addFile("topic.md", "# topic\n\nA language-free topic.\n");
                try {
                    var fs = x.getAPIEnvironment().getFileSystem();
                    fs.mountRom("lua", "rom/lang/lua", lua);
                    fs.mountRom("man", "rom/man", topics);
                } catch (FileSystemException e) {
                    throw new IllegalStateException(e);
                }
            }
        }));
    }

    /** The evaluator of the js REPL (#42), without a terminal. */
    @Test
    void repl() {
        run("repl.js");
    }

    /** stripmine against a simulated world: pattern, veins, junk, fluids, unloading, resuming after restarts. */
    /** The storage module (#95): atomic values, a restart between write and rename, journals, locks. */
    @Test
    void storage() {
        run("storage.js");
    }

    @Test
    void stripmine() {
        run("stripmine.js");
    }

    /** The canvas module (#90) and the framebuffer of a TTY (#91). */
    @Test
    void canvas() {
        run("canvas.js");
    }

    /** The rules of the games (worm, falling, paint), without a terminal. */
    @Test
    void games() {
        run("games.js");
    }

    /** Node's events, os and path, the event bus in system, the ROM wrappers around native modules (#62). */
    @Test
    void modules() {
        run("modules.js");
    }

    /** The shell without a terminal: parsing, expansion, scripts, subshells, every program's metadata (M7). */
    @Test
    void shell() {
        run("shell.js");
    }

    /** The Linux basics (M8): files and stdin, errors, exit codes, pipelines. */
    @Test
    void coreutils() {
        run("coreutils.js");
    }

    /** What plain-JS {@code require} sees of every ROM module (#49). */
    @Test
    void exports() {
        run("exports.js");
    }

    /** ES module imports (default, namespace, named) of native, ROM and compiled modules (#49). */
    @Test
    void interop() {
        run("interop.js", "interop-lib.js");
    }

    /** TextEncoder, TextDecoder, atob / btoa and the Uint8Array base64 / hex methods (M2). */
    @Test
    void encoding() {
        run("encoding.js");
    }

    /** URL and URLSearchParams (M2). */
    @Test
    void url() {
        run("url.js");
    }

    /** DOMException, Event, EventTarget, AbortController / AbortSignal, the {@code signal} of timers/promises (M2). */
    @Test
    void abort() {
        run("abort.js");
    }

    /** structuredClone (M2). */
    @Test
    void structuredClone() {
        run("structured-clone.js");
    }
}
