-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of src/test/ts/stdio/redstone.ts (bundled cables: channels keyed by dye id), with rs and the screen's
-- consoles.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local redstone = require("redstone")

local WHITE, ORANGE, BLUE, RED = 0, 1, 11, 14

--- The channels that are on, as "a,b,c" in dye order.
local function on(states)
    local channels = {}
    for dye = 0, 15 do
        if states[dye] then channels[#channels + 1] = tostring(dye) end
    end
    return table.concat(channels, ",")
end

local function count(states)
    local n = 0
    for _ in pairs(states) do n = n + 1 end
    return n
end

eq(require("rs"), redstone, "rs is redstone")

-- Plain signals.
eq(redstone.getSides(), { "bottom", "top", "back", "front", "right", "left" })
redstone.setOutput("top", true)
eq(redstone.getOutput("top"), true)
redstone.setAnalogOutput("top", 7)
eq(redstone.getAnalogOutput("top"), 7)
eq(redstone.getAnalogueOutput("top"), 7)
redstone.setOutput("top", false)
eq(redstone.getInput("top"), false)
eq(redstone.getAnalogInput("top"), 0)

-- Reading: every channel, keyed by dye id.
local initial = redstone.getBundledOutput("top")
eq(count(initial), 16)
eq(initial[RED], false)
eq(initial[WHITE], false)
eq(on(initial), "", "nothing on")

-- Writing: the channels named change, the others stay.
redstone.setBundledOutput("top", { [RED] = true, [WHITE] = true })
eq(on(redstone.getBundledOutput("top")), "0,14")
redstone.setBundledOutput("top", { [BLUE] = true, [WHITE] = false })
eq(on(redstone.getBundledOutput("top")), "11,14", "on and off in one call, red stays")
redstone.setBundledOutput("top", {})
eq(on(redstone.getBundledOutput("top")), "11,14", "nothing named: no change")
redstone.setBundledOutput("back", redstone.getBundledOutput("top"))
eq(on(redstone.getBundledOutput("back")), "11,14", "what get returns, set takes")
-- Keys 1..n are dye ids too, not a list.
redstone.setBundledOutput("front", { [ORANGE] = true })
eq(on(redstone.getBundledOutput("front")), "1", "orange alone")
redstone.setBundledOutput("front", { true, true })
eq(on(redstone.getBundledOutput("front")), "1,2", "a sequence names dyes 1 and 2")

-- All channels at once.
redstone.setAllBundledOutput("top", true)
eq(count(redstone.getBundledOutput("top")), 16)
eq(on(redstone.getBundledOutput("top")), "0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15")
redstone.setAllBundledOutput("top", false)
redstone.setAllBundledOutput("back", false)
redstone.setAllBundledOutput("front", false)
eq(on(redstone.getBundledOutput("top")), "")

-- Input: nothing is connected.
eq(on(redstone.getBundledInput("top")), "")

-- Keys are dye ids (0–15), values booleans.
throws(function() redstone.setBundledOutput("top", { [16] = true }) end)
throws(function() redstone.setBundledOutput("top", { red = true }) end)
throws(function() redstone.setBundledOutput("top", { [RED] = 1 }) end)
throws(function() redstone.setBundledOutput("top", "red") end, "ERR_INVALID_ARG_TYPE")
eq(on(redstone.getBundledOutput("top")), "", "nothing changed by the failed calls")

-- The screen's consoles count from 1.
local screen = require("screen")
local consoles = screen.getConsoleCount()
ok(consoles >= 1, "at least one console")
eq(#screen.getConsoles(), consoles)
ok(screen.getVisible() >= 1, "the visible console counts from 1")
ok(screen.getConsole(1) ~= nil, "console 1 is the first")
throws(function() screen.getConsole(0) end)
eq(type(screen.isColor()), "boolean")
eq(type(screen.isActive()), "boolean")
