---@meta internal/pocket

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---Control the current pocket computer: add or remove its upgrades, and find out which way it faces.
---@class PocketAPI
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

---Which way the pocket computer faces: the way its holder looks.
---@return PocketFacing
function pocket.getFacing() end

return pocket
