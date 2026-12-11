---@meta internal/pocket

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---Control the current pocket computer: add or remove its upgrade, and find out which way it faces.
---@class PocketAPI
local pocket = {}

---Search the player's inventory for another upgrade, replacing the existing one with that item if found.
---@return boolean
---@return string|nil
function pocket.equipBack() end

---Remove the pocket computer's current upgrade.
---@return boolean
---@return string|nil
function pocket.unequipBack() end

---Which way the pocket computer faces: the way its holder looks.
---@return PocketFacing
function pocket.getFacing() end

return pocket
