-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- events in Lua (20.L, L2b): EventEmitter and the helpers once / on. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local events = require("events")
local async = require("internal/async")
local EventEmitter = events.EventEmitter

local e = EventEmitter.new()
local seen = {}
local function a(x) seen[#seen + 1] = "a" .. x end
local function b(x) seen[#seen + 1] = "b" .. x end
eq(e:on("x", a), e)
e:prependListener("x", b)
e:once("x", function(x) seen[#seen + 1] = "once" .. x end)
eq(e:listenerCount("x"), 3)
eq(e:emit("x", 1), true)
eq(e:emit("x", 2), true)
eq(seen, { "b1", "a1", "once1", "b2", "a2" })
eq(e:emit("none"), false)
eq(e:listeners("x"), { b, a })
eq(e:eventNames(), { "x" })
e:off("x", b)
eq(e:listeners("x"), { a })
e:removeListener("x", a)
eq(e:listenerCount("x"), 0)
eq(e:eventNames(), {})

-- newListener / removeListener events.
local log = {}
e:on("newListener", function(name) log[#log + 1] = "new " .. tostring(name) end)
e:on("removeListener", function(name) log[#log + 1] = "removed " .. tostring(name) end)
e:on("y", a)
e:off("y", a)
eq(log, { "new removeListener", "new y", "removed y" })
e:removeAllListeners()
eq(e:eventNames(), {})

-- An unhandled "error" is raised; errorMonitor sees it first.
local monitored
e:on(events.errorMonitor, function(err) monitored = err end)
local err = throws(function() e:emit("error", "boom") end, "ERR_UNHANDLED_ERROR")
eq(err.message, "Unhandled error. (type string ('boom'))")
eq(monitored, "boom")
local object = { name = "Error", message = "bad" }
local ok2, raised = pcall(e.emit, e, "error", object)
eq(ok2, false)
eq(raised, object, "an error object is raised as it is")

-- Limits.
eq(e:getMaxListeners(), 10)
e:setMaxListeners(3)
eq(events.getMaxListeners(e), 3)
events.setMaxListeners(5)
eq(EventEmitter.new():getMaxListeners(), 5)
events.setMaxListeners(1, e)
eq(e:getMaxListeners(), 1)
events.setMaxListeners(10)
throws(function() e:setMaxListeners(-1) end, "ERR_OUT_OF_RANGE")
throws(function() e:on("x", 5) end, "ERR_INVALID_ARG_TYPE")
eq(events.listenerCount(e, "x"), 0)
eq(events.getEventListeners(e, "x"), {})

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
setImmediate(function() emitter:emit("ready", 1, nil, 3) end)
local x, y, z = events.once(emitter, "ready")
eq({ x, y, z }, { 1, nil, 3 })
eq(emitter:listenerCount("ready"), 0, "once removes its listener")
eq(emitter:listenerCount("error"), 0)
setImmediate(function() emitter:emit("error", { name = "Error", code = "EX", message = "failed" }) end)
local failed = throws(events.once, "EX", emitter, "ready")
eq(failed.message, "failed")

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
setImmediate(function() stream:emit("data", "c") end)
eq(async.await(task), { "a", "b", "c" })
eq(stream:listenerCount("data"), 0, "close removes the listener")

local failing = EventEmitter.new()
local iterate = async.run(function()
    for _ in events.on(failing, "data") do end
end)
setImmediate(function() failing:emit("error", { name = "Error", code = "EBAD", message = "x" }) end)
local okIterate, iterateErr = pcall(async.await, iterate)
eq(okIterate, false)
eq(iterateErr.code, "EBAD")
ok(failing:listenerCount("data") == 0)
