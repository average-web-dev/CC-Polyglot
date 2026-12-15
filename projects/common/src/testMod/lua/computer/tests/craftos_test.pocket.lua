-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's pocket API in CraftOS (20.3 F): equipBack puts the wireless modem from the player's inventory into module
-- slot 1, which CC sees on "back" (rednet opens it there); unequipBack takes it out; both answer as CC's.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/pocket.lua", [=[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end
local function result(...) return table.pack(...) end

eq(false, peripheral.isPresent("back"), "nothing on the back")
local r = result(pocket.unequipBack())
eq(false, r[1], "nothing to unequip")
eq("Nothing to unequip", r[2], "unequipBack's reason")

eq(true, pocket.equipBack(), "equipBack")
eq("modem", peripheral.getType("back"), "the modem on the back")
eq("back", table.concat(peripheral.getNames(), ","), "the module has no other name")
rednet.open("back")
eq(true, rednet.isOpen("back"), "rednet on the modem")
r = result(pocket.equipBack())
eq(false, r[1], "no other module to swap in")
eq("Cannot find a valid upgrade", r[2], "equipBack's reason")

eq(true, pocket.unequipBack(), "unequipBack")
eq(false, peripheral.isPresent("back"), "the back is empty again")

eq(nil, pocket.getModules, "not CC's")
eq(nil, pocket.equipModule, "not CC's")
print("pocket ok")
]=])

local pipe = assert(io.popen("craftos -s /pocket.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("pocket ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
