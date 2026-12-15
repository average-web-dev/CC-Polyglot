-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- A typical CC inventory script under `craftos -s` (20.9): over the wired modem behind the computer it finds a barrel
-- and a shulker box on the network, moves the barrel's diamonds into the box by the box's network name, and waits for
-- the barrel's peripheral_detach (Craftos_Test.Wired_network breaks the barrel once the diamonds have moved).

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/move.lua", [=[
local modem = peripheral.wrap("back")
assert(modem and peripheral.hasType("back", "peripheral_hub"), "a wired modem behind")
assert(not modem.isWireless(), "wired")

local barrel, box
for _, name in ipairs(modem.getNamesRemote()) do
    if modem.hasTypeRemote(name, "minecraft:barrel") then barrel = name end
    if modem.hasTypeRemote(name, "minecraft:shulker_box") then box = name end
end
assert(barrel and box, "both on the network: " .. table.concat(modem.getNamesRemote(), ","))
assert(modem.isPresentRemote(barrel), "isPresentRemote")
assert(modem.callRemote(barrel, "size") == 27, "callRemote")

local names = {}
for _, inventory in ipairs({ peripheral.find("inventory") }) do names[#names + 1] = peripheral.getName(inventory) end
assert(#names == 2, "peripheral.find: " .. table.concat(names, ","))

local source = peripheral.wrap(barrel)
assert(source.list()[1].count == 3, "three diamonds")
assert(source.pushItems(box, 1) == 3, "moved")
assert(peripheral.call(box, "getItemDetail", 1).name == "minecraft:diamond", "in the box")
print("moved")

local _, name = os.pullEvent("peripheral_detach")
assert(name == barrel, "the barrel's name, got " .. tostring(name))
assert(not peripheral.isPresent(barrel), "gone")
print("network ok")
]=])

local pipe = assert(io.popen("craftos -s /move.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("network ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
