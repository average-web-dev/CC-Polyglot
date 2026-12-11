-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- system in Lua (20.L, L2): the natives, processes, the event bus. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local system = require("system")

eq(system.getComputerID(), 0)
eq(type(system.clock()), "number")
eq(system.Signal.SIGKILL, 9)

local date = system.gameDate()
eq(type(date.year), "number")
ok(date.hour >= 0 and date.hour < 24)

local me = system.process(process.pid)
eq(me.pid, process.pid)
local found = false
for _, info in ipairs(system.processes()) do
    if info.pid == process.pid then found = true end
end
ok(found, "processes() lists this process")
throws(system.process, "ERR_INVALID_ARG_TYPE", "1")
throws(system.process, "ERR_OUT_OF_RANGE", 1.5)

local seen = {}
local function listener(a, b) seen[#seen + 1] = a .. b end
eq(system.on("lua_test", listener), system)
eq(system.listenerCount("lua_test"), 1)
system.emit("lua_test", "x", "y")
system.off("lua_test", listener)
eq(system.listenerCount("lua_test"), 0)
system.once("lua_test", listener)
system.emit("lua_test", "p", "q")
system.emit("lua_test", "r", "s")
throws(system.on, "ERR_INVALID_ARG_TYPE", "lua_test", 5)
throws(system.on, "ERR_INVALID_ARG_TYPE", 5, listener)

-- Each listener runs as a task of its own, started by emit.
eq(seen, { "xy", "pq" })
