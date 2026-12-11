---@meta

---How the blocks around a turtle reach a fluid item equipped on it (a tank), only while it is equipped on a turtle.
---@class EquipmentFluidExchange
local EquipmentFluidExchange = {}

---Set how much fluid (mB/t) a block on a side of the turtle may put into this tank.
---@param side ComputerSide
---@param rate number
function EquipmentFluidExchange:setFillRate(side, rate) end

---Get how much fluid (mB/t) a block on a side of the turtle may put into this tank.
---@param side ComputerSide
---@return number
function EquipmentFluidExchange:getFillRate(side) end

---Set how much fluid (mB/t) a block on a side of the turtle may take out of this tank.
---@param side ComputerSide
---@param rate number
function EquipmentFluidExchange:setDrainRate(side, rate) end

---Get how much fluid (mB/t) a block on a side of the turtle may take out of this tank.
---@param side ComputerSide
---@return number
function EquipmentFluidExchange:getDrainRate(side) end

---Get the server's maximum fill rate (mB/t): a higher fill rate is capped to it.
---@return number
function EquipmentFluidExchange:getMaxFillRate() end

---Get the server's maximum drain rate (mB/t): a higher drain rate is capped to it.
---@return number
function EquipmentFluidExchange:getMaxDrainRate() end

---Move fluid from this tank into the block on a side of the turtle (a tank, a machine).
---@param side ComputerSide
---@param amount? number
---@param fluid? string
---@return number
function EquipmentFluidExchange:transferFluid(side, amount, fluid) end

---Move fluid from the block on a side of the turtle into this tank.
---@param side ComputerSide
---@param amount? number
---@param fluid? string
---@return number
function EquipmentFluidExchange:absorbFluid(side, amount, fluid) end
