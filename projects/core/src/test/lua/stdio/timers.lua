-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- timers in Lua (20.L, L2b): the globals, require("timers") and timers/async, on a real computer whose clock
-- advances one game tick (50 ms) at a time. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local timers = require("timers")
local ta = require("timers/async")
local system = require("system")

local function ticks() return math.floor(system.clock() * 20 + 0.5) end

eq(timers.setTimeout, setTimeout)
eq(timers.clearInterval, clearInterval)
eq(timers.setImmediate, setImmediate)
eq(timers.async, ta)

throws(setTimeout, "ERR_INVALID_ARG_TYPE", nil, 1)
throws(setInterval, "ERR_INVALID_ARG_TYPE", "code", 1)
throws(setImmediate, "ERR_INVALID_ARG_TYPE")

-- Timeout and Immediate objects.
local probe = setTimeout(function() end, 1000)
eq(probe:hasRef(), true)
eq(probe:unref(), probe)
eq(probe:hasRef(), false)
probe:ref()
probe:close()
local immediate = setImmediate(function() end)
eq(immediate:unref():hasRef(), false)
clearImmediate(immediate)

-- Order: immediates before timers, arguments passed on.
local order = {}
setTimeout(function(a, b) order[#order + 1] = "timeout " .. a .. b end, 0, "x", "y")
setImmediate(function(a) order[#order + 1] = "immediate " .. a end, "z")
local cleared = setTimeout(function() order[#order + 1] = "cleared" end, 0)
clearTimeout(cleared)
clearTimeout(cleared)
local byId = setTimeout(function() order[#order + 1] = "by id" end, 0)
clearTimeout(byId.id)
ta.setTimeout(100)
eq(order, { "immediate z", "timeout xy" })

-- An interval runs until it is cleared.
local count = 0
local interval
interval = setInterval(function()
    count = count + 1
    if count == 3 then clearInterval(interval) end
end, 50)
ta.setTimeout(400)
eq(count, 3)

-- refresh restarts the countdown.
local fired = false
local refreshed = setTimeout(function() fired = true end, 150)
ta.setTimeout(100)
refreshed:refresh()
ta.setTimeout(100)
eq(fired, false, "refreshed")
ta.setTimeout(100)
eq(fired, true)

-- timers/async.
local start = ticks()
eq(ta.setTimeout(200, "value"), "value")
ok(ticks() - start >= 4, "waited 4 ticks")
eq(ta.setImmediate("now"), "now")
eq(ta.setTimeout(1, nil, { ref = false }), nil)
throws(ta.setTimeout, "ERR_INVALID_ARG_TYPE", 1, nil, 5)
ta.scheduler.wait(50)
ta.scheduler.yield()

local seen = {}
local iterator = ta.setInterval(50, "tick")
for i, value in iterator do
    seen[#seen + 1] = i .. value
    if i == 3 then iterator:close() end
end
eq(seen, { "1tick", "2tick", "3tick" })
