---@meta

---Methods for interacting with tanks and other fluid storage blocks.
---@class AbstractFluidMethods
local AbstractFluidMethods = {}

---Get all "tanks" in this fluid storage.
---@return table<number, FluidBasicDetail>
function AbstractFluidMethods:tanks() end

---Get every tank of this fluid storage, empty ones included, in order (the first entry is tank 1 of tanks).
---@return TankInfo[]
function AbstractFluidMethods:getTanks() end

---Get the capacity of all tanks together.
---@return number
function AbstractFluidMethods:getCapacity() end

---Get what this storage allows for a fluid: whether fluids may go in and out at all, and how much of the fluid one transfer would move right now.
---@param fluidName? string
---@return FluidLimits
function AbstractFluidMethods:getFluidLimits(fluidName) end

---Move a fluid from one fluid container to another connected one.
---@param toName string
---@param limit? number
---@param fluidName? string
---@return number
function AbstractFluidMethods:pushFluid(toName, limit, fluidName) end

---Move a fluid from a connected fluid container into this one.
---@param fromName string
---@param limit? number
---@param fluidName? string
---@return number
function AbstractFluidMethods:pullFluid(fromName, limit, fluidName) end
