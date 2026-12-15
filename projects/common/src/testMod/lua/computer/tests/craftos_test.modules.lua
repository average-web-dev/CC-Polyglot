-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- A turtle's modules and hands in CraftOS (20.3 turtle C): the first two modules that are devices are CC's upgrades on
-- "left" and "right" (here a wireless modem) and hide the chest beside on the left; rednet opens the modem by its side.
-- The crafting upgrade is CC's workbench on the free side, "right" (#97 P3): CC's turtle.lua finds it for craft, which
-- crafts from the inventory as in CC. equipLeft / equipRight swap the selected slot with that hand (the pickaxe starts
-- in the right hand).

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/modules.lua", [=[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

eq("modem", peripheral.getType("left"), "the modem on the left")
eq(true, peripheral.call("left", "isWireless"), "a wireless modem")
eq("workbench", peripheral.getType("right"), "the crafting upgrade on the right")
local names = peripheral.getNames()
table.sort(names)
eq("left,right", table.concat(names, ","), "the modules hide the chest and have no other names")
eq(nil, peripheral.find("minecraft:chest"), "the chest is hidden")

rednet.open("left")
eq(true, rednet.isOpen("left"), "rednet on the modem")

eq("function", type(turtle.craft), "CC's turtle.lua found the workbench")
turtle.select(1)
eq(true, turtle.craft(0), "a recipe matches")
eq(1, turtle.getItemCount(1), "craft(0) uses nothing")
eq(true, turtle.craft(), "craft")
eq("minecraft:oak_planks", turtle.getItemDetail(1).name, "the planks")
eq(4, turtle.getItemCount(1), "four planks")
-- A plank in the far corner: no 3 x 3 holds both, so no recipe matches.
turtle.transferTo(16, 1)
local ok, reason = turtle.craft()
eq(false, ok, "nothing may lie outside the recipe's 3 x 3")
eq("No matching recipes", reason, "CC's reason")
turtle.select(16)
turtle.transferTo(1, 1)
turtle.select(1)

eq(nil, turtle.getEquippedLeft(), "an empty left hand")
eq("minecraft:diamond_pickaxe", turtle.getEquippedRight().name, "the pickaxe in the right hand")
turtle.select(2)
eq(true, turtle.equipRight(), "an empty slot takes the right hand's item")
eq(nil, turtle.getEquippedRight(), "the right hand is empty")
eq(1, turtle.getItemCount(2), "the pickaxe in the slot")
eq(true, turtle.equipLeft(), "equipLeft")
eq("minecraft:diamond_pickaxe", turtle.getEquippedLeft().name, "the pickaxe in the left hand")
eq(0, turtle.getItemCount(2), "the slot gave it")
print("modules ok")
]=])

local pipe = assert(io.popen("craftos -s /modules.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("modules ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
