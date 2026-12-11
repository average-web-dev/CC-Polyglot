-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- process in Lua (20.L, L2b). Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws

eq(require("process"), process)
eq(process.platform, "computercraft")
eq(type(process.pid), "number")
-- As in Node: the interpreter, then the script (JS's argv[0] and argv[1]).
eq(process.argv[2], "/test.lua")
eq(process.argv0, process.argv[1])
eq(process.execArgv, {})
eq(process.cwd(), "/")

-- chdir resolves against the working directory and checks the target.
require("fs").mkdirSync("/work/sub", { recursive = true })
process.chdir("work")
eq(process.cwd(), "/work")
process.chdir("sub/..//sub")
eq(process.cwd(), "/work/sub")
process.chdir("/")
local err = throws(process.chdir, "ENOENT", "missing")
eq(err.syscall, "chdir")
eq(err.path, "missing")
eq(err.message, "ENOENT: no such file or directory, chdir '/' -> 'missing'")
require("fs").writeFileSync("/work/file", "x")
throws(process.chdir, "ENOTDIR", "/work/file")
throws(process.chdir, "ERR_INVALID_ARG_TYPE", 5)

-- hrtime and uptime.
local t = process.hrtime()
eq(#t, 2)
local diff = process.hrtime(t)
ok(diff[1] >= 0 and diff[2] >= 0 and diff[2] < 1e9)
ok(process.uptime() >= 0)

-- Listeners: "exit" and the catchable signals only.
local function listener() end
eq(process.on("SIGUSR1", listener), process)
eq(process.listenerCount("SIGUSR1"), 1)
process.off("SIGUSR1", listener)
eq(process.listenerCount("SIGUSR1"), 0)
throws(process.on, "EINVAL", "SIGKILL", listener)
throws(process.on, "ERR_INVALID_ARG_VALUE", "data", listener)

-- A signal to itself.
local caught
process.once("SIGUSR2", function(name) caught = name end)
eq(process.kill(process.pid, "SIGUSR2"), true)
require("timers/async").setTimeout(50)
eq(caught, "SIGUSR2")
throws(process.kill, "ESRCH", 9999)
throws(process.kill, "ERR_UNKNOWN_SIGNAL", process.pid, "SIGNOPE")
throws(process.kill, "ERR_INVALID_ARG_TYPE", "1")

-- nextTick runs before timers.
local order = {}
setTimeout(function() order[#order + 1] = "timeout" end, 0)
process.nextTick(function(v) order[#order + 1] = "tick " .. v end, 1)
require("timers/async").setTimeout(100)
eq(order, { "tick 1", "timeout" })
throws(process.nextTick, "ERR_INVALID_ARG_TYPE", 5)

process.emitWarning("careful", "DeprecationWarning", "DEP0001")
