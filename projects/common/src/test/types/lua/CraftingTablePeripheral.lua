---@meta

---The workbench peripheral allows you to craft items within the turtle's inventory.
---@class CraftingTablePeripheral: IPeripheral
---@field type "workbench"
local CraftingTablePeripheral = {}

---Craft items using the recipe in the turtle's inventory.
---@param count? number
---@return boolean
function CraftingTablePeripheral:craft(count) end
