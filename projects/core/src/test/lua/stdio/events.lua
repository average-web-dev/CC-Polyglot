-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- events in Lua (20.L, L2b, trimmed in L7): EventEmitter and the helpers once / on. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local events = require("events")
local async = require("internal/async")
local timer = require("timer")
local EventEmitter = events.EventEmitter

local e = EventEmitter.new()
local seen = {}
local function a(x) seen[#seen + 1] = "a" .. x end
local function b(x) seen[#seen + 1] = "b" .. x end
eq(e:on("x", a), e)
e:on("x", b)
e:once("x", function(x) seen[#seen + 1] = "once" .. x end)
eq(e:listenerCount("x"), 3)
eq(e:emit("x", 1), true)
eq(e:emit("x", 2), true)
eq(seen, { "a1", "b1", "once1", "a2", "b2" })
eq(e:emit("none"), false)
e:off("x", b)
eq(e:listenerCount("x"), 1)
e:off("x", a)
eq(e:listenerCount("x"), 0)
for _, name in ipairs({ "prependListener", "addListener", "removeListener", "listeners", "eventNames",
    "setMaxListeners", "getMaxListeners" }) do
    eq(e[name], nil, name .. " is JS's (trimmed in L7)")
end
eq(events.errorMonitor, nil)
eq(events.setMaxListeners, nil)

-- newListener / removeListener events.
local log = {}
e:on("newListener", function(name) log[#log + 1] = "new " .. tostring(name) end)
e:on("removeListener", function(name) log[#log + 1] = "removed " .. tostring(name) end)
e:on("y", a)
e:off("y", a)
eq(log, { "new removeListener", "new y", "removed y" })
e:removeAllListeners()
eq(e:listenerCount("newListener"), 0)

-- An unhandled "error" is raised.
local err = throws(function() e:emit("error", "boom") end, "ERR_UNHANDLED_ERROR")
eq(err.message, "Unhandled error. (type string ('boom'))")
local object = { name = "Error", message = "bad" }
local ok2, raised = pcall(e.emit, e, "error", object)
eq(ok2, false)
eq(raised, object, "an error object is raised as it is")

throws(function() e:on("x", 5) end, "ERR_INVALID_ARG_TYPE")

-- A subclass without calling new.
local Sub = setmetatable({}, { __index = EventEmitter })
Sub.__index = Sub
local s = setmetatable({}, Sub)
local got
s:on("z", function(v) got = v end)
s:emit("z", 7)
eq(got, 7)

-- events.once waits in a task; an "error" first is raised.
local emitter = EventEmitter.new()
timer.immediate(function() emitter:emit("ready", 1, nil, 3) end)
local x, y, z = events.once(emitter, "ready")
eq({ x, y, z }, { 1, nil, 3 })
eq(emitter:listenerCount("ready"), 0, "once removes its listener")
eq(emitter:listenerCount("error"), 0)
timer.immediate(function() emitter:emit("error", { name = "Error", code = "EX", message = "failed" }) end)
local failed = throws(events.once, "EX", emitter, "ready")
eq(failed.message, "failed")
local none, late = events.once(emitter, "ready", { timeout = 20 })
eq({ none, late.code }, { nil, "ERR_TIMEOUT" }, "nil and the error after the timeout")
eq(emitter:listenerCount("ready"), 0, "the timeout removes the listener")
timer.immediate(function() emitter:emit("ready", "in time") end)
eq(events.once(emitter, "ready", { timeout = 1000 }), "in time")
throws(events.once, "ERR_OUT_OF_RANGE", emitter, "ready", { timeout = -1 })

-- events.on: every event, queued, until close.
local stream = EventEmitter.new()
local iterator = events.on(stream, "data")
local task = async.run(function()
    local items = {}
    for args in iterator do
        items[#items + 1] = args[1]
        if #items == 3 then iterator:close() end
    end
    return items
end)
stream:emit("data", "a")
stream:emit("data", "b")
timer.immediate(function() stream:emit("data", "c") end)
eq(async.await(task), { "a", "b", "c" })
eq(stream:listenerCount("data"), 0, "close removes the listener")

local failing = EventEmitter.new()
local iterate = async.run(function()
    for _ in events.on(failing, "data") do end
end)
timer.immediate(function() failing:emit("error", { name = "Error", code = "EBAD", message = "x" }) end)
local okIterate, iterateErr = pcall(async.await, iterate)
eq(okIterate, false)
eq(iterateErr.code, "EBAD")
ok(failing:listenerCount("data") == 0)

-- events.on with a timeout: a wait longer than it ends the loop.
local quiet = EventEmitter.new()
local count = 0
timer.immediate(function() quiet:emit("tick") end)
for _ in events.on(quiet, "tick", { timeout = 30 }) do count = count + 1 end
eq(count, 1)
eq(quiet:listenerCount("tick"), 0)
