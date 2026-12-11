// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

/**
 * Lua programs (Phase 20.1, the runtime before the CraftOS environment) started from the real bash: the registry picks
 * Lua by the extension or a shebang, the kernel starts it on the shared host, and it shares pipes, exit codes and
 * signals with JavaScript.
 */
class StdioLuaTest {
    private static MemoryMount files() {
        return new MemoryMount()
            .addFile("hello.lua", """
                print("hello from lua " .. table.concat({...}, ","))
                io.write("pid ", os.getpid() > 0 and "ok" or "none", "\\n")
                """)
            .addFile("tool", """
                #!/usr/bin/env lua
                print("shebang " .. #arg .. " " .. arg[0])
                return 3
                """)
            .addFile("exit.lua", "os.exit(tonumber(...))")
            .addFile("fail.lua", "local t = nil\nprint(t.x)")
            .addFile("syntax.lua", "print(")
            .addFile("natives.lua", """
                local fs = require("internal/fs")
                print("exists " .. tostring(fs.exists("/hello.lua")) .. " " .. tostring(fs.exists("/nothing")))
                print(fs.readFile("/data.txt", { encoding = "utf8" }))
                local ok, err = pcall(fs.readFile)
                print("error " .. tostring(err) .. " " .. err.kind)
                print("missing " .. select(2, pcall(require, "internal/nothing")))
                -- A parameter that takes bytes gets the string's bytes, not its UTF-8 text read as Latin-1.
                print("hex " .. require("internal/codec").hexEncode("\\xC3\\xA9!"))
                """)
            .addFile("data.txt", "some data")
            .addFile("spin.lua", """
                print("spinning")
                while true do pcall(function() while true do end end) end
                """);
    }

    private static void waitForPrompt(TerminalHarness h) {
        h.waitFor("an empty '/ $' prompt", x -> x.line(x.cursorY()).equals("/ $"));
    }

    @Test
    void lua_programs_run_from_bash() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            h.enter("/hello.lua a b | cat; echo status $?");
            h.waitForText("hello from lua a,b");
            h.waitForText("pid ok");
            h.waitForText("status 0");
            waitForPrompt(h);
            h.enter("/tool x y; echo status $?");
            h.waitForText("shebang 2 /tool");
            h.waitForText("status 3");
            waitForPrompt(h);
            h.enter("/exit.lua 4; echo status $?");
            h.waitForText("status 4");
            waitForPrompt(h);
            h.enter("/fail.lua; echo status $?");
            h.waitForText("fail.lua:2: attempt to index");
            h.waitForText("status 1");
            waitForPrompt(h);
            h.enter("/syntax.lua; echo status $?");
            h.waitForText("syntax.lua");
            h.waitForText("status 1");
            waitForPrompt(h);
        }
    }

    @Test
    void lua_programs_call_natives() {
        try (var h = TerminalHarness.boot(files(), 80, 30)) {
            waitForPrompt(h);
            h.enter("/natives.lua");
            h.waitForText("exists true false");
            h.waitForText("some data");
            h.waitForText("error bad argument #1 to 'readFile' (string expected, got nil) ARGUMENT_TYPE");
            h.waitForText("missing module 'internal/nothing' not found");
            h.waitForText("hex c3a921");
            waitForPrompt(h);
        }
    }

    @Test
    void ctrl_c_ends_a_busy_lua_program() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            h.enter("/spin.lua");
            h.waitForText("spinning");
            h.ctrl('C');
            waitForPrompt(h);
            h.enter("echo status $?");
            h.waitForText("status 130");
            waitForPrompt(h);
        }
    }
}
