---@meta

---Moving items between an item equipped on a turtle (a shulker box) and the turtle's own inventory.
---@class EquipmentInventoryExtras
local EquipmentInventoryExtras = {}

---Move items from the equipped item into the turtle's inventory.
---@param fromSlot number Counts from 1.
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function EquipmentInventoryExtras:pushItemsToTurtle(fromSlot, limit, toSlot) end

---Move items from the turtle's inventory into the equipped item.
---@param fromSlot? number Counts from 1.
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function EquipmentInventoryExtras:pullItemsFromTurtle(fromSlot, limit, toSlot) end
