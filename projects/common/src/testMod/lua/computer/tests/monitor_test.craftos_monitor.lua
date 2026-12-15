-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CraftOS on a monitor (20.5 C): a CC script draws on the monitor in front through CC's monitor methods, runs CC's
-- `monitor` program there and waits for a touch (CC's monitor_touch: the side and the cell only). The palette it
-- changed is the monitor's own again once CraftOS has ended. Monitor_Test.Craftos_monitor checks the monitor's text.

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local DEFAULT_RED = 0xCC4C4C
local tty = require("internal/peripheral").call("front", "getTty")
-- The TTY's colour index 1 is CC's red.
eq(DEFAULT_RED, tty.getPaletteColor(1), "red before CraftOS")

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/hi.lua", 'print("on monitor")\n')
save("/mon.lua", [[
local function check(value, message) if not value then error(message, 2) end end

check(peripheral.getType("front") == "monitor", "a monitor")
for _, method in ipairs(peripheral.getMethods("front")) do check(method ~= "getTty", "no method of ours") end
check(not pcall(peripheral.call, "front", "getTty"), "getTty is not CraftOS's")

local mon = peripheral.wrap("front")
check(mon.isColour(), "an advanced monitor")
mon.setTextScale(1)
check(mon.getTextScale() == 1, "the scale")
local width = mon.getSize()
mon.setBackgroundColour(colours.black)
mon.clear()
mon.setCursorPos(1, 1)
mon.setTextColour(colours.red)
mon.write("hello")
mon.setCursorPos(width - 1, 1)
mon.write("xyz")
mon.setCursorPos(2, 2)
mon.blit("ab", "01", "ff")
mon.setPaletteColour(colours.red, 0x123456)
local shown = require("internal/peripheral").call("front", "getTty").getPaletteColor(1)
check(shown == 0x123456, "the monitor shows the new red, got " .. tostring(shown))

mon.setTextColour(colours.white)
mon.setCursorPos(1, 3)
shell.run("monitor", "front", "/hi.lua")

mon.setCursorPos(1, 4)
mon.write("touch me")
local event = table.pack(os.pullEvent("monitor_touch"))
check(event.n == 4 and event[2] == "front", "CC's monitor_touch: side, x, y")
check(type(event[3]) == "number" and type(event[4]) == "number", "the cell")
mon.setCursorPos(1, 4)
mon.clearLine()
mon.write("touched")
]])

-- CraftOS's errors come back with its output.
local pipe = assert(io.popen("craftos -s /mon.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
eq(true, ok, "craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
eq(DEFAULT_RED, tty.getPaletteColor(1), "red is back after CraftOS")
