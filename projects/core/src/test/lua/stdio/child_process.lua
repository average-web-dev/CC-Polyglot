-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of src/test/ts/stdio/child_process.ts: programs (in JS and in Lua) run as processes of their own.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local async = require("async")
local child_process = require("child_process")
local spawn, spawnSync, execSync, run =
    child_process.spawn, child_process.spawnSync, child_process.execSync, child_process.run

fs.mkdir("/progs/sub", { recursive = true })
fs.writeFile("/progs/hello.js", [[
exports.main = function (args, cwd) {
    process.stdout.write('hello ' + args.join(',') + ' in ' + cwd + '\n');
    process.stderr.write('to stderr\n');
    process.chdir('sub');
    process.exitCode = 4;
};]])
fs.writeFile("/progs/exit.js", "exports.main = function () { process.exit(3); };")
fs.writeFile("/progs/greet.js", "exports.main = function (args, cwd) { console.log('hi ' + args.join(',') + ' in ' + cwd); };")
fs.writeFile("/progs/fail.js", "exports.main = function () { throw new Error('broken'); };")
fs.writeFile("/progs/echo.js", [[
exports.main = function () {
    process.stdin.on('data', function (line) { process.stdout.write('got ' + line); process.exit(0); });
};]])
fs.writeFile("/progs/forever.js", "exports.main = function () { require('system').sleep(100000); };")
fs.writeFile("/progs/flood.lua", 'io.write(string.rep("x", tonumber(arg[1])))')
fs.writeFile("/progs/upper.lua", 'for line in io.lines() do io.write(line:upper(), "\\n") end')
fs.writeFile("/progs/hello.lua", [[
local args = { ... }
io.write("lua " .. table.concat(args, ",") .. " in " .. process.cwd() .. "\n")
process.exitCode = 6
]])

-- ── spawnSync ───────────────────────────────────────────────────────────────────

local r = spawnSync("/progs/hello.js", { "a", "b" }, { stdio = "pipe", cwd = "/progs" })
eq(r.status, 4, "process.exitCode")
eq(r.stdout, "hello a,b in /progs\n")
eq(r.stderr, "to stderr\n")
eq(process.cwd(), "/", "a child's chdir does not move the parent")
ok(r.pid > 0, "pid")

eq(spawnSync("/progs/exit.js", {}, { stdio = "pipe" }).status, 3, "process.exit(3)")

local failed = spawnSync("/progs/fail.js", {}, { stdio = "pipe" })
eq(failed.status, 1, "a failing program exits with 1")
ok(string.find(failed.stderr, "broken", 1, true), "and reports its error on its stderr: " .. failed.stderr)

local missing, missingErr = spawnSync("/progs/missing.js")
eq(missing, nil, "no such program: nil and the error")
eq(missingErr.code, "ENOENT")
eq(missingErr.path, "/progs/missing.js")

local flood, floodErr = spawnSync("/progs/hello.js", {}, { stdio = "pipe", cwd = "/progs", maxBuffer = 4 })
eq(flood, nil, "too much output: nil and the error")
eq(floodErr.code, "ERR_CHILD_PROCESS_STDIO_MAXBUFFER")
eq(floodErr.stdout, "hell", "with what was collected")
throws(function() spawnSync("/progs/hello.js", "x") end, "ERR_INVALID_ARG_TYPE", "a misuse raises")

-- A program in another language, found without its extension.
local lua = spawnSync("/progs/hello", { "x" }, { stdio = "pipe", cwd = "/progs" })
eq(lua.stdout, "hello x in /progs\n", "the .js is found first, as the shell does")
lua = spawnSync("/progs/hello.lua", { "x", "y" }, { stdio = "pipe", cwd = "/progs" })
eq(lua.stdout, "lua x,y in /progs\n")
eq(lua.status, 6)

-- What a piped stdin reads.
local echoed = spawnSync("/progs/echo.js", {}, { stdio = "pipe", input = "pong\n" })
eq(echoed.stdout, "got pong\n")

-- ── spawn ───────────────────────────────────────────────────────────────────────

local function waitClose(child)
    return async.await(1, function(callback) child:on("close", callback) end)
end

local child = spawn("/progs/echo.js")
eq({ io.type(child.stdin), io.type(child.stdout) }, { "file", "file" }, "the pipes are files")
eq(child.stdin:write("ping\n"), child.stdin)
local code, signal = waitClose(child)
eq({ code, signal }, { 0 })
eq(child.stdout:read("a"), "got ping\n", "a pipe, no TTY: no echo, the data as written; kept until read")
eq(child.stdout:read(), nil)
eq(child.exitCode, 0)

-- A Lua child reading its piped input with io.lines; its output read while it runs, a line as it comes.
child = spawn("/progs/upper.lua")
local closing = async.run(waitClose, child)
child.stdin:write("one\n")
eq(child.stdout:read("L"), "ONE\n")
child.stdin:write("two\n")
eq(child.stdin:close(), true, "the child's input ends")
eq(child.stdout:read("a"), "TWO\n")
eq(async.await(closing), 0)

-- "close" follows "exit" at once, but nothing the child wrote is lost: what is still in its pipe stays readable.
local capacity = require("internal/pty").createPipe():getCapacity()
child = spawn("/progs/flood.lua", { tostring(capacity) })
eq(waitClose(child), 0, "the child wrote a full pipe and ended")
eq(#child.stdout:read("a"), capacity, "all of it, after close")
eq(child.stdout:read(), nil)

-- More than the pipe holds: the child waits for this reader, which reads up to the end while close is awaited.
child = spawn("/progs/flood.lua", { tostring(capacity * 5) })
closing = async.run(waitClose, child)
eq(#child.stdout:read("a"), capacity * 5)
eq(async.await(closing), 0)

local none, noneErr = spawn("/progs/missing.js")
eq({ none, noneErr.code }, { nil, "ENOENT" }, "spawn: nil and the error")

local sleeper = spawn("/progs/forever.js")
eq(sleeper:kill(), true)
code, signal = waitClose(sleeper)
eq({ code, signal }, { nil, "SIGTERM" })
eq(sleeper.killed, true)
eq(sleeper:kill(), false, "already exited")
throws(function() sleeper:kill("SIGNOPE") end, "ERR_UNKNOWN_SIGNAL")

-- ── execSync (through bash -c) ───────────────────────────────────────────

eq(execSync("/progs/greet.js x", { cwd = "/progs" }), "hi x in /progs\n")
local out, err = execSync("/progs/exit.js")
eq(out, nil, "execSync: nil and the error for a non-zero status")
eq({ err.code, err.status, err.signal }, { 3, 3, nil })
eq(err.cmd, "/progs/exit.js")

local _, failedHello = execSync("/progs/hello.js y", { cwd = "/progs" })
eq({ failedHello.code, failedHello.stdout }, { 4, "hello y in /progs\n" }, "status 4 is a failure, with the output")
eq(child_process.exec, nil, "no callback form in Lua (L7)")

-- ── run ─────────────────────────────────────────────────────────────────────────

eq(run("/progs/greet.js", { "run" }), true, "status 0: true")
local ran, runErr = run("/progs/exit.js")
eq(ran, nil, "as os.execute: nil and the error")
eq({ runErr.code, runErr.status, runErr.message }, { 3, 3, "/progs/exit.js exited with status 3" })
local gone, goneErr = run("/progs/missing")
eq({ gone, goneErr.code, goneErr.path }, { nil, "ENOENT", "/progs/missing" })
