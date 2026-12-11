---@meta

---Methods for interacting with blocks which store energy.
---@class AbstractEnergyMethods
local AbstractEnergyMethods = {}

---Get the energy of this block.
---@return number
function AbstractEnergyMethods:getEnergy() end

---Get the maximum amount of energy this block can store.
---@return number
function AbstractEnergyMethods:getEnergyCapacity() end

---Get what this storage allows: whether energy may go in and out at all, and how much one transfer would move right now (as far as the free space and the stored energy allow).
---@return EnergyLimits
function AbstractEnergyMethods:getEnergyLimits() end

---Move energy from this storage to another connected one.
---@param toName string
---@param limit? number
---@return number
function AbstractEnergyMethods:pushEnergy(toName, limit) end

---Move energy from another connected storage into this one.
---@param fromName string
---@param limit? number
---@return number
function AbstractEnergyMethods:pullEnergy(fromName, limit) end
