---@meta

---Charging the turtle from an item equipped on it (a battery), and the item from the turtle.
---@class EquipmentEnergyExtras
local EquipmentEnergyExtras = {}

---Charge the turtle from the equipped item, at most the turtle's getMaxChargeRate() in one call.
---@param limit? number
---@return number
function EquipmentEnergyExtras:pushEnergyToTurtle(limit) end

---Charge the equipped item from the turtle's energy, at most the turtle's getMaxDischargeRate() in one call.
---@param limit? number
---@return number
function EquipmentEnergyExtras:pullEnergyFromTurtle(limit) end
