// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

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

    private static String resource(String name) {
        try (var stream = StdioLuaLibraryTest.class.getClassLoader().getResourceAsStream("lua-fixtures/stdio/" + name)) {
            return new String(Objects.requireNonNull(stream, name).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void run(String name) {
        var mount = new MemoryMount()
            .addFile("test.js", RUNNER)
            .addFile("prelude.lua", resource("prelude.lua"))
            .addFile("test.lua", resource(name));
        ComputerBootstrap.run(mount, x -> {
        }, MAX_SECONDS);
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

    @Test
    void fs() {
        run("fs.lua");
    }

    @Test
    void events() {
        run("events.lua");
    }

    @Test
    void timers() {
        run("timers.lua");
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
}
