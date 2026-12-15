// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import org.junit.jupiter.api.Test;

import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.KEY_ENTER;
import static dev.averagewebdev.ccpolyglot.core.tty.GlfwKeys.KEY_UP;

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
                io.write("pid ", process.pid > 0 and "ok" or "none", "\\n")
                """)
            .addFile("tool", """
                #!/usr/bin/env lua
                print("shebang " .. #arg .. " " .. arg[0])
                process.exitCode = 3
                """)
            .addFile("exit.lua", "os.exit(tonumber(...))")
            .addFile("fail.lua", "local t = nil\nprint(t.x)")
            .addFile("syntax.lua", "print(")
            .addFile("natives.lua", """
                local fs = require("internal/fs")
                print("exists " .. tostring(fs.exists("/hello.lua")) .. " " .. tostring(fs.exists("/nothing")))
                print(fs.readFile("/data.txt", { encoding = "utf8" }))
                local ok, err = pcall(fs.readFile)
                print("error " .. tostring(err))
                print("kind " .. err.kind)
                print("code " .. err.code .. " " .. tostring(err.traceback:find("natives.lua:", 1, true) ~= nil))
                local _, missing = pcall(require, "internal/nothing")
                print("missing " .. missing.code .. " " .. tostring(missing))
                -- A parameter that takes bytes gets the string's bytes, not its UTF-8 text read as Latin-1.
                print("hex " .. require("internal/codec").hexEncode("\\xC3\\xA9!"))
                """)
            .addFile("data.txt", "some data")
            .addFile("loop.lua", """
                local async = require("async")
                local events = require("internal/events")
                local loop = require("internal/loop")
                local mod = require("./lib/mod")
                print("require " .. mod.name .. " " .. tostring(require("./lib/mod") == mod) .. " " .. require.resolve("async"))
                process.on("exit", function(code) print("exit listener " .. code) end)
                require("timer").after(50, function() print("timeout fired") end)
                events.on("tick", function(n)
                    print("listener " .. n)
                    async.sleep(50)
                    print("listener done " .. n)
                end)
                events.emit("tick", 1)
                print("emitted")
                print("main " .. async.await(async.run(function() async.sleep(100) return "slept" end)))
                local order = {}
                for i, _, value in async.iter({
                    async.run(function() async.sleep(100) return "slow" end),
                    async.run(function() return "fast" end),
                }) do order[#order + 1] = i .. value end
                print("iter " .. table.concat(order, ","))
                local ok, err = pcall(async.timeout, 50, async.run(function() async.sleep(5000) end))
                print("timeout " .. tostring(ok) .. " " .. err.code)
                local parent = async.run(function()
                    async.run(function() error("child boom", 0) end)
                    async.sleep(5000)
                    return "never"
                end)
                print("parent " .. tostring(async.pawait(parent)) .. " " .. select(2, async.pawait(parent)))
                local slow = async.run(function() async.sleep(5000) end)
                async.checkpoint()
                slow:close()
                print("closed " .. select(2, async.pawait(slow)).code .. " " .. slow:status())
                local failed, data = async.await(1, loop.call, require("internal/fs").readFile, "/data.txt", { encoding = "utf8" })
                print("call " .. tostring(failed) .. " " .. data)
                """)
            .addFile("lib/mod.lua", "return { name = 'mod' }")
            .addFile("sum.lua", """
                local first = io.read("n")
                local rest = io.read("l")
                print("first " .. first .. " rest [" .. rest .. "]")
                local total = 0
                for line in io.lines() do total = total + tonumber(line) end
                print("total " .. total .. " eof " .. tostring(io.read("a")) .. " " .. tostring(io.read()))
                print("tty " .. tostring(process.stdin.isTTY) .. " " .. tostring(process.stdout.isTTY))
                """)
            .addFile("ask.lua", """
                io.write("name? ")
                local name = io.stdin:read()
                print("hello " .. name)
                process.stdin:setRawMode(true)
                process.stdin:on("keydown", function(key)
                    print("key " .. key.code .. " columns " .. process.stdout.columns)
                    process.exit(0)
                end)
                """)
            .addFile("readline.lua", """
                local readline = require("readline")
                local name = readline.readline("name? ", { default = "Al", history = "rl-test" })
                print("hello " .. name)
                print("again " .. readline.readline("again? ", { history = "rl-test" }))
                local line, err = readline.readline("eof? ")
                print("eof " .. tostring(line) .. " " .. err.code)
                local ticked = false
                require("timer").after(0, function() ticked = true end)
                print("async " .. require("readline/async").readline("async? ") .. " " .. tostring(ticked))
                process.on("SIGINT", function() end)
                print("abort " .. select(2, readline.readline("abort? ")).code)
                """)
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
            h.waitForText("stack traceback:");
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
            h.waitForText("error TypeError: bad argument #1 to 'readFile' (string expected, got nil)");
            h.waitForText("kind ARGUMENT_TYPE");
            h.waitForText("code ERR_INVALID_ARG_TYPE true");
            h.waitForText("missing MODULE_NOT_FOUND Error: Cannot find module 'internal/nothing'");
            h.waitForText("hex c3a921");
            waitForPrompt(h);
        }
    }

    @Test
    void lua_programs_run_on_the_loop() {
        try (var h = TerminalHarness.boot(files(), 80, 30)) {
            waitForPrompt(h);
            h.enter("/loop.lua; echo status $?");
            h.waitForText("require mod true /rom/lib/async.lua");
            h.waitForText("listener 1");
            h.waitForText("emitted");
            h.waitForText("timeout fired");
            h.waitForText("listener done 1");
            h.waitForText("main slept");
            h.waitForText("iter 2fast,1slow");
            h.waitForText("timeout false ERR_TIMEOUT");
            h.waitForText("parent false child boom");
            h.waitForText("closed ERR_TASK_CLOSED completed");
            h.waitForText("call nil some data");
            h.waitForText("exit listener 0");
            h.waitForText("status 0");
            waitForPrompt(h);
        }
    }

    @Test
    void lua_programs_read_standard_input() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            h.enter("echo -e '12 apples\\n3\\n4' | /sum.lua | cat");
            h.waitForText("first 12 rest [ apples]");
            h.waitForText("total 7 eof  nil");
            h.waitForText("tty false false");
            waitForPrompt(h);
            h.enter("/ask.lua");
            h.waitForText("name?");
            h.enter("Ada");
            h.waitForText("hello Ada");
            h.type("x");
            h.waitForText("key KeyX columns 51");
            waitForPrompt(h);
        }
    }

    @Test
    void lua_readline_edits_a_line() {
        try (var h = TerminalHarness.boot(files(), 51, 30)) {
            waitForPrompt(h);
            h.enter("/readline.lua");
            h.waitForText("name? Al");
            h.enter("ex");
            h.waitForText("hello Alex");
            h.waitForText("again?");
            h.key(KEY_UP);
            h.waitForText("again? Alex");
            h.key(KEY_ENTER);
            h.waitForText("again Alex");
            h.waitForText("eof?");
            h.ctrl('D');
            h.waitForText("eof nil EOF");
            h.waitForText("async?");
            h.enter("hi");
            h.waitForText("async hi true");
            h.waitForText("abort?");
            h.ctrl('C');
            h.waitForText("abort ABORT");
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
