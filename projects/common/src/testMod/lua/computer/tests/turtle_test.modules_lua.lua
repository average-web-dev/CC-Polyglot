-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The module API from Lua: a wireless modem (slot 1) plugged in as a module is a device of its own name, while "left"
-- stays the chest beside the turtle; module slots count from 1. Slot 2 holds a diamond pickaxe.

local turtle = require("turtle")
local peripheral = require("peripheral")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local function codeOf(fn, ...)
    local ok, err = pcall(fn, ...)
    if ok then return "no error" end
    return type(err) == "table" and err.code or tostring(err)
end

local chest = peripheral.getDeviceOn("left")
eq(true, chest ~= nil and peripheral.hasType(chest, "minecraft:chest"), "the chest beside the turtle is on the left")

local name = turtle.equipModule()
eq("string", type(name))
eq(true, peripheral.hasType(name, "modem"), "the module is a modem")
eq(false, peripheral.hasType(name, "turtle_module"), "only equipment modules are turtle_module devices")
eq(chest, peripheral.getDeviceOn("left"), "the left is still the chest")

local modules = turtle.getModules()
eq(1, #modules)
eq(1, modules[1].slot, "module slots count from 1")
eq(name, modules[1].name)
eq("cc_polyglot:wireless_modem_normal", modules[1].item.name)

eq("ERR_TURTLE_NOT_MODULE", codeOf(turtle.equipModule), "slot 1 is empty now")
turtle.select(2)
eq("ERR_TURTLE_NOT_MODULE", codeOf(turtle.equipModule), "a pickaxe is no module")
turtle.select(1)

eq(true, turtle.unequipModule(name))
eq(false, turtle.unequipModule(name), "no module of that name any more")
eq(false, peripheral.isPresent(name), "its device is gone")
eq(0, #turtle.getModules())

eq("ERR_TURTLE_NO_SPACE", codeOf(turtle.equipModule, 3), "a turtle has two module slots")
local again = turtle.equipModule(2)
eq(2, turtle.getModules()[1].slot, "into the given module slot")
eq(true, peripheral.isPresent(again))
eq(true, turtle.unequipModule(2))
eq(false, turtle.unequipModule(2), "the slot is empty")
eq("cc_polyglot:wireless_modem_normal", turtle.getItemDetail(1).name, "the modem is back in the selected slot")
