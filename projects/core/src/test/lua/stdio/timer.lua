-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- timer in Lua (20.L, L7): Timer handles from after / every / immediate and timer/async, on a real computer whose
-- clock advances one game tick (50 ms) at a time. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local timer = require("timer")
local ta = require("timer/async")
local system = require("system")

local function ticks() return math.floor(system.clock() * 20 + 0.5) end

eq(timer.async, ta)
-- No timer globals in Lua.
eq(setTimeout, nil)
eq(setInterval, nil)
eq(setImmediate, nil)
eq(clearTimeout, nil)

throws(timer.after, "ERR_INVALID_ARG_TYPE", nil, function() end)
throws(timer.after, "ERR_INVALID_ARG_TYPE", 10, nil)
throws(timer.every, "ERR_INVALID_ARG_TYPE", 10, "code")
throws(timer.immediate, "ERR_INVALID_ARG_TYPE")

-- Timer handles.
local probe = timer.after(1000, function() end)
eq(getmetatable(probe), timer.Timer)
eq(probe:isActive(), true)
eq(probe:hasRef(), true)
eq(probe:unref(), probe)
eq(probe:hasRef(), false)
probe:ref()
eq(probe:cancel(), probe)
eq(probe:isActive(), false)
probe:cancel()
local immediate = timer.immediate(function() end)
eq(immediate:unref():hasRef(), false)
immediate:cancel()
eq(immediate:isActive(), false)

-- Order: immediates before timers, arguments passed on.
local order = {}
local once = timer.after(0, function(a, b) order[#order + 1] = "after " .. a .. b end, "x", "y")
timer.immediate(function(a) order[#order + 1] = "immediate " .. a end, "z")
local cancelled = timer.after(0, function() order[#order + 1] = "cancelled" end)
cancelled:cancel()
ta.after(100)
eq(order, { "immediate z", "after xy" })
eq(once:isActive(), false)

-- every runs until it is cancelled.
local count = 0
local interval
interval = timer.every(50, function()
    count = count + 1
    if count == 3 then interval:cancel() end
end)
ta.after(400)
eq(count, 3)
eq(interval:isActive(), false)

-- reset restarts the countdown, also of a timer that already ran.
local fired = 0
local reset = timer.after(150, function() fired = fired + 1 end)
ta.after(100)
reset:reset()
ta.after(100)
eq(fired, 0, "reset")
ta.after(100)
eq(fired, 1)
reset:reset()
eq(reset:isActive(), true)
ta.after(200)
eq(fired, 2, "ran again")

-- timer/async.
local start = ticks()
eq(ta.after(200, "value"), "value")
ok(ticks() - start >= 4, "waited 4 ticks")
eq(ta.immediate("now"), "now")
eq(ta.after(1, nil, { ref = false }), nil)
throws(ta.after, "ERR_INVALID_ARG_TYPE", 1, nil, 5)
throws(ta.after, "ERR_INVALID_ARG_TYPE", "1")

local seen = {}
local iterator = ta.every(50, "tick")
for n, value in iterator do
    seen[#seen + 1] = n .. value
    if n == 3 then iterator:close() end
end
eq(seen, { "1tick", "2tick", "3tick" })
