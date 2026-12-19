-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's refuel in CraftOS over the burner (20.3 turtle B): coal and a lava bucket burn in the burner and refuel waits
-- for their energy, the empty bucket comes back into its slot, a charged battery discharges into the turtle, and the
-- failures answer with CC's reasons. A coal burns in a tick here (Craftos_Test.Refuel). Our fuel gives more moves
-- than CC's (fuel_to_energy_factor), in the same ratios.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/refuel.lua", [=[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end
local function result(...) return table.pack(...) end

eq(0, turtle.getFuelLevel(), "no fuel")

turtle.select(3)
local r = result(turtle.refuel())
eq(false, r[1], "dirt")
eq("Items not combustible", r[2], "dirt's reason")
turtle.select(6)
r = result(turtle.refuel())
eq(false, r[1], "an empty slot")
eq("No items to combust", r[2], "the empty slot's reason")
local ok, err = pcall(turtle.refuel, -1)
eq(false, ok, "a negative count")
eq(true, tostring(err):find("Refuel count -1 out of range", 1, true) ~= nil, "the count's error: " .. tostring(err))

turtle.select(1)
eq(true, turtle.refuel(0), "coal is fuel")
eq(3, turtle.getItemCount(1), "refuel(0) burns nothing")
eq(true, turtle.refuel(1), "one coal")
eq(2, turtle.getItemCount(1), "one coal gone")
local coal = turtle.getFuelLevel()
eq(true, coal > 0, "a coal's fuel")
eq(true, turtle.refuel(), "the rest of the coal")
eq(0, turtle.getItemCount(1), "all coal gone")
eq(3 * coal, turtle.getFuelLevel(), "three coal")

turtle.select(2)
eq(true, turtle.refuel(), "the lava")
eq("minecraft:bucket", turtle.getItemDetail(2).name, "the bucket comes back")
-- A lava bucket burns 12.5 times as long as a coal, in CC as here.
eq(3 * coal + coal * 25 / 2, turtle.getFuelLevel(), "a lava bucket's fuel")

turtle.select(5)   -- the battery: the turtle's fourth slot is CC's 5 on a 3 x 3
local before = turtle.getFuelLevel()
eq(true, turtle.refuel(), "the battery")
eq("cctest:battery", turtle.getItemDetail(5).name, "the battery comes back")
-- 1000 FE at the default 20 FE per move.
eq(before + 50, turtle.getFuelLevel(), "the battery's 1000 FE")
r = result(turtle.refuel())
eq(false, r[1], "an empty battery")
eq("Items not combustible", r[2], "the empty battery's reason")
print("refuel ok")
]=])

local pipe = assert(io.popen("craftos -s /refuel.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("refuel ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
