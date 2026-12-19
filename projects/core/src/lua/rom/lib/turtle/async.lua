-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `turtle/async`: the forms of `turtle` that wait in a task (turtle/promises.ts in Lua). A turtle command takes
--- ticks; a blocking `turtle` call parks the whole process meanwhile, these only the task, so its other tasks go on.

local native = require("internal/turtle")
local loop = require("internal/loop")
local async = require("internal/async")
local validators = require("internal/validators")

local M = {}

local function settled(err, ...)
    if err ~= nil then error(err, 0) end
    return ...
end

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
    local fn = native[name]
    -- loop.call takes the callback first.
    M[name] = function(...) return settled(async.await(1, loop.call, fn, ...)) end
end

--- The natives take a Java int.
local MAX_AMOUNT = 2147483647
--- Milliseconds between two transfers: one tick.
local ENERGY_PERIOD = 50

local function until_(transfer, side, amount)
    validators.validateInteger(amount, "amount", 0, MAX_AMOUNT)
    local total = 0
    while total < amount do
        local moved = transfer(side, amount - total)
        if moved == 0 then break end
        total = total + moved
        async.sleep(ENERGY_PERIOD)
    end
    return total
end

--- `turtle.absorbUntil` in a task.
function M.absorbUntil(side, amount) return until_(M.absorbEnergy, side, amount) end

--- `turtle.transferUntil` in a task.
function M.transferUntil(side, amount) return until_(M.transferEnergy, side, amount) end

--- `turtle.chargeToFull` in a task.
function M.chargeToFull(side) return M.absorbUntil(side, M.getEnergyCapacity() - M.getEnergy()) end

--- `turtle.drainEmpty` in a task.
function M.drainEmpty(side) return M.transferUntil(side, M.getEnergy()) end

return M
