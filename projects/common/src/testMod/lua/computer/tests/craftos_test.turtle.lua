-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's turtle API in CraftOS (20.3 turtle A): a CC script digs the stone in front with the turtle's pickaxe hand,
-- moves until the chest stops it, drops into and sucks from the chest, moves items between slots, goes back and
-- places the cobblestone it dug (CC's place is our use). Every action answers true, or false and CC's reason.
-- Craftos_Test.Turtle checks the world afterwards.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/turtle.lua", [=[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local fuel = turtle.getFuelLevel()
eq("number", type(fuel), "fuel in moves")
eq(true, fuel > 0, "some fuel")
eq(true, turtle.getFuelLimit() >= fuel, "the limit")

eq(1, turtle.getSelectedSlot(), "slots from 1")
eq(2, turtle.getItemCount(1), "the dirt")
eq(62, turtle.getItemSpace(1), "the space")
eq(true, turtle.detect(), "the stone")
local found, info = turtle.inspect()
eq(true, found, "inspect")
eq("minecraft:stone", info.name, "inspect's name")
eq(false, turtle.compare(), "dirt is not stone")

eq(true, turtle.dig(), "dig")
local dug, why = turtle.dig()
eq(false, dug, "nothing left to dig")
eq("Nothing to dig here", why, "dig's reason")
local none, reason = turtle.inspect()
eq(false, none, "nothing to inspect")
eq("No block to inspect", reason, "inspect's reason")
eq(false, pcall(turtle.dig, "nowhere"), "a hand that does not exist")

eq(true, turtle.forward(), "forward")
local moved, blocked = turtle.forward()
eq(false, moved, "the chest stops it")
eq("Movement obstructed", blocked, "forward's reason")

eq(true, turtle.select(1), "select")
eq(true, turtle.drop(1), "drop into the chest")
eq(1, turtle.getItemCount(1), "one dirt left")
eq(true, turtle.suck(), "suck it back")
eq(2, turtle.getItemCount(1), "two again")
eq(true, turtle.transferTo(5, 1), "transferTo")
eq(1, turtle.getItemCount(5), "moved to slot 5")
eq("minecraft:dirt", turtle.getItemDetail(5).name, "getItemDetail")
eq(true, turtle.compareTo(5), "compareTo")
turtle.select(16)
local empty, nothing = turtle.drop()
eq(false, empty, "an empty slot")
eq("No items to drop", nothing, "drop's reason")

eq(true, turtle.turnLeft(), "turnLeft")
eq(true, turtle.turnRight(), "turnRight")
eq(true, turtle.back(), "back")

local cobble
for slot = 1, 16 do
    local item = turtle.getItemDetail(slot)
    if item and item.name == "minecraft:cobblestone" then cobble = slot end
end
eq("number", type(cobble), "the dug cobblestone")
turtle.select(cobble)
eq(true, turtle.place(), "place")
local placed, block = turtle.inspect()
eq("minecraft:cobblestone", placed and block.name, "the placed block")
eq(nil, turtle.getItemDetail(cobble), "the slot is used up")
turtle.select(16)
local nothingPlaced, noItems = turtle.place()
eq(false, nothingPlaced, "an empty slot")
eq("No items to place", noItems, "place's reason")

eq(nil, turtle.use, "not CC's")
eq(nil, turtle.getFacing, "not CC's")
eq(nil, turtle.equipModule, "not CC's")
eq(nil, turtle.getEnergy, "not CC's")
print("turtle ok")
]=])

local pipe = assert(io.popen("craftos -s /turtle.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("turtle ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
