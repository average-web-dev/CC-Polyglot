-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of src/test/ts/stdio/child_process.ts: programs (in JS and in Lua) run as processes of their own.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local async = require("async")
local child_process = require("child_process")
local spawn, spawnSync, exec, execSync, run =
    child_process.spawn, child_process.spawnSync, child_process.exec, child_process.execSync, child_process.run

fs.mkdirSync("/progs/sub", { recursive = true })
fs.writeFileSync("/progs/hello.js", [[
exports.main = function (args, cwd) {
    process.stdout.write('hello ' + args.join(',') + ' in ' + cwd + '\n');
    process.stderr.write('to stderr\n');
    process.chdir('sub');
    process.exitCode = 4;
};]])
fs.writeFileSync("/progs/exit.js", "exports.main = function () { process.exit(3); };")
fs.writeFileSync("/progs/greet.js", "exports.main = function (args, cwd) { console.log('hi ' + args.join(',') + ' in ' + cwd); };")
fs.writeFileSync("/progs/fail.js", "exports.main = function () { throw new Error('broken'); };")
fs.writeFileSync("/progs/echo.js", [[
exports.main = function () {
    process.stdin.on('data', function (line) { process.stdout.write('got ' + line); process.exit(0); });
};]])
fs.writeFileSync("/progs/forever.js", "exports.main = function () { require('system').sleep(100000); };")
fs.writeFileSync("/progs/hello.lua", [[
local args = { ... }
io.write("lua " .. table.concat(args, ",") .. " in " .. process.cwd() .. "\n")
process.exitCode = 6
]])

-- ── spawnSync ───────────────────────────────────────────────────────────────────

local r = spawnSync("/progs/hello.js", { "a", "b" }, { stdio = "pipe", cwd = "/progs" })
eq(r.status, 4, "process.exitCode")
eq(r.stdout, "hello a,b in /progs\n")
eq(r.stderr, "to stderr\n")
eq(r.error, nil)
eq(process.cwd(), "/", "a child's chdir does not move the parent")
ok(r.pid > 0, "pid")

eq(spawnSync("/progs/exit.js", {}, { stdio = "pipe" }).status, 3, "process.exit(3)")

local failed = spawnSync("/progs/fail.js", {}, { stdio = "pipe" })
eq(failed.status, 1, "a failing program exits with 1")
ok(string.find(failed.stderr, "broken", 1, true), "and reports its error on its stderr: " .. failed.stderr)

local missing = spawnSync("/progs/missing.js")
eq(missing.status, nil)
eq(missing.error.code, "ENOENT")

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
local output = ""
child.stdout:on("data", function(d) output = output .. d end)
child.stdin:write("ping\n")
local code, signal = waitClose(child)
eq({ code, signal }, { 0 })
eq(output, "got ping\n", "a pipe, no TTY: no echo, the data as written")
eq(child.exitCode, 0)

local sleeper = spawn("/progs/forever.js")
eq(sleeper:kill(), true)
code, signal = waitClose(sleeper)
eq({ code, signal }, { nil, "SIGTERM" })
eq(sleeper.killed, true)
eq(sleeper:kill(), false, "already exited")
throws(function() sleeper:kill("SIGNOPE") end, "ERR_UNKNOWN_SIGNAL")

-- ── exec / execSync (through bash -c) ───────────────────────────────────────────

eq(execSync("/progs/greet.js x", { cwd = "/progs" }), "hi x in /progs\n")
local err = throws(function() execSync("/progs/exit.js") end)
eq(err.status, 3, "execSync raises for a non-zero status")

local execError, execOutput = async.await(1, function(callback)
    exec("/progs/hello.js y", { cwd = "/progs" }, callback)
end)
eq(execError.code, 4, "status 4 is a failure")
eq(execOutput, "hello y in /progs\n")

-- ── run ─────────────────────────────────────────────────────────────────────────

eq(run("/progs/exit.js"), 3)
eq(throws(function() run("/progs/missing") end, "ENOENT").path, "/progs/missing")
