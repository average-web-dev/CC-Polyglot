-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `turtle`: the turtle (turtle.ts in Lua), around the native `internal/turtle`, with the energy helpers. Slots count
--- from 1. A command parks the whole process until the turtle did it; `turtle/async` waits in a task instead.

local native = require("internal/turtle")
local system = require("system")
local validators = require("internal/validators")

local turtle = {}
for _, name in ipairs({
    "absorbEnergy", "attack", "attackDown", "attackUp", "back", "burn", "clearGrid", "compare", "compareDown", "compareTo",
    "compareUp", "craft", "detect", "detectDown", "detectUp", "dig", "digDown", "digUp", "down", "drop", "dropDown",
    "dropUp", "emptyBurner", "equip", "equipModule", "fillBurner", "forward", "fromGrid", "getBurner", "getChargeRate",
    "getDischargeRate", "getEnergy", "getEnergyCapacity", "getEnergyPerMovement", "getFacing", "getGrid", "getHand", "getInventorySize", "getItemCount",
    "getItemDetail", "getItemSpace", "getMaxChargeRate", "getMaxDischargeRate", "getModules", "getSelectedSlot", "hasCrafting", "hasHands", "inspect", "inspectDown", "inspectEntity", "inspectEntityDown",
    "inspectEntityUp", "inspectUp", "isEnergyNeeded", "isMiningTool", "isTool",
    "select", "setBurnerMode", "setChargeRate",
    "setDischargeRate", "suck", "suckDown", "suckUp", "toGrid", "transferEnergy", "transferTo", "turnLeft", "turnRight",
    "unequip", "unequipModule", "up", "use", "useDown", "useUp",
}) do
    turtle[name] = native[name]
end

--- The natives take a Java int.
local MAX_AMOUNT = 2147483647
--- Ticks between two transfers (each is limited by the server's charge / discharge rate).
local ENERGY_PERIOD = 1

--- Move energy with `transfer(side, n)` until `amount` arrived or nothing moves any more; the energy moved.
local function until_(transfer, side, amount)
    validators.validateInteger(amount, "amount", 0, MAX_AMOUNT)
    local total = 0
    while total < amount do
        local moved = transfer(side, amount - total)
        if moved == 0 then break end
        total = total + moved
        system.sleep(ENERGY_PERIOD)
    end
    return total
end

--- Pull energy from the block on `side` until `amount` FE arrived or nothing moves any more (the source is dry, the
--- turtle full or the rate 0). Returns the energy absorbed.
function turtle.absorbUntil(side, amount) return until_(native.absorbEnergy, side, amount) end

--- Push energy into the block on `side` until `amount` FE arrived there or nothing moves any more.
function turtle.transferUntil(side, amount) return until_(native.transferEnergy, side, amount) end

--- Fill the turtle's energy store from the block on `side`; returns the energy absorbed.
function turtle.chargeToFull(side)
    return turtle.absorbUntil(side, native.getEnergyCapacity() - native.getEnergy())
end

--- Empty the turtle's energy store into the block on `side`; returns the energy transferred.
function turtle.drainEmpty(side)
    return turtle.transferUntil(side, native.getEnergy())
end

return turtle
