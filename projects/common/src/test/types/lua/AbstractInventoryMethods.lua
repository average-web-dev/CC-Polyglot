---@meta

---Methods for interacting with inventories.
---@class AbstractInventoryMethods
local AbstractInventoryMethods = {}

---Get the size of this inventory.
---@return number
function AbstractInventoryMethods:size() end

---List all items in this inventory.
---@return table<number, ItemBasicDetail>
function AbstractInventoryMethods:list() end

---Get detailed information about an item.
---@param slot number Counts from 1.
---@return ItemDetail|nil
function AbstractInventoryMethods:getItemDetail(slot) end

---Get the maximum number of items which can be stored in this slot.
---@param slot number Counts from 1.
---@return number
function AbstractInventoryMethods:getItemLimit(slot) end

---Move items from one slot of this inventory to another slot of it.
---@param fromSlot number Counts from 1.
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function AbstractInventoryMethods:moveItems(fromSlot, limit, toSlot) end

---Push items from one inventory to another connected one.
---@param toName string
---@param fromSlot number Counts from 1.
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function AbstractInventoryMethods:pushItems(toName, fromSlot, limit, toSlot) end

---Pull items from a connected inventory into this one.
---@param fromName string
---@param fromSlot number Counts from 1.
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function AbstractInventoryMethods:pullItems(fromName, fromSlot, limit, toSlot) end
