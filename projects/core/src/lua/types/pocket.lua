-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta pocket

---Control the current pocket computer: add or remove its upgrades, find out which way it faces and what its player looks at, and take its action keys.
---@class PocketModule
local pocket = {}

---Search the player's inventory for another upgrade, replacing the one in a slot with that item if found.
---@param side? "top"|"bottom"
---@return boolean
---@return string|nil
function pocket.equip(side) end

---Remove the upgrade in one of the pocket computer's slots.
---@param side? "top"|"bottom"
---@return boolean
---@return string|nil
function pocket.unequip(side) end

---The energy the pocket computer carries: the sum of its batteries (energy tools do not count).
---@return number
function pocket.getEnergy() end

---The most energy the pocket computer can carry: the summed capacity of its batteries.
---@return number
function pocket.getEnergyCapacity() end

---Which way the pocket computer faces: the way its holder looks.
---@return PocketFacing
function pocket.getFacing() end

---What the player carrying the pocket computer looks at: the block or entity under their crosshair, within their reach, as they see it.
---@return PocketTargetDetail|nil
function pocket.inspect() end

---Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process.
---@param action number
---@param label string
---@param options? PocketActionOptions
function pocket.registerAction(action, label, options) end

---Give up an action key the calling process holds, as a normal registration or a fallback.
---@param action number
---@return boolean
function pocket.unregisterAction(action) end

---The registered action keys, by action: for each, the normal registration and the fallback, if there are any.
---@return PocketActionRegistration[]
function pocket.getActions() end

return pocket
