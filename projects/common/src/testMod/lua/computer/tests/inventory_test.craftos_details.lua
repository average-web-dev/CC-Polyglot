-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Item and fluid details in CraftOS (20.3 C): CC's fields in CC's form, slots and tank indices from 1, fluid amounts
-- in mB. Our own fields may be there too, as other mods' detail providers add theirs in CC. A barrel holds 5 diamonds
-- in its second slot and a stick named "Wand" in its third; a storage test block holds 3000 mB of lava.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/details.lua", [[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local barrel = peripheral.find("inventory")
eq(27, barrel.size(), "size")
local list = barrel.list()
eq(nil, list[1], "the first slot is empty")
eq("minecraft:diamond", list[2].name, "list name")
eq(5, list[2].count, "list count")
eq(nil, list[2].nbt, "no nbt hash without components")
eq("minecraft:stick", list[3].name, "the stick")
eq("string", type(list[3].nbt), "a renamed item has CC's nbt hash")

local detail = barrel.getItemDetail(3)
eq("minecraft:stick", detail.name, "detail name")
eq(1, detail.count, "detail count")
eq("Wand", detail.displayName, "displayName")
eq(64, detail.maxCount, "maxCount")
eq(list[3].nbt, detail.nbt, "the same hash in both forms")
eq(true, detail.tags["minecraft:planks"] == nil and type(detail.tags) == "table", "tags as a table")
eq(nil, barrel.getItemDetail(1), "an empty slot")
-- The loader decides the limit (64 on Fabric, the container's 99 on NeoForge), as in CC.
eq(true, barrel.getItemLimit(2) >= 64, "item limit")

local tank = peripheral.find("fluid_storage")
local tanks = tank.tanks()
eq("minecraft:lava", tanks[1].name, "tank name")
eq(3000, tanks[1].amount, "amount in mB")
eq(nil, tanks[0], "tanks count from 1")

eq(2, barrel.pushItems(peripheral.getName(barrel), 2, 2, 1), "push into the first slot")
eq(2, barrel.getItemDetail(1).count, "moved")
print("details ok")
]])

local pipe = assert(io.popen("craftos -s /details.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("details ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
