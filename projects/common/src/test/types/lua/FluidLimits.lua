---@meta

---The limits of a fluid storage for one fluid.
---@class FluidLimits
---@field fluid? string The fluid these limits are for, or null if the storage is empty and none was given.
---@field canInsert boolean Whether fluids may be inserted at all.
---@field canExtract boolean Whether fluids may be extracted at all.
---@field maxInsert number The amount of the fluid one transfer would insert now, in millibuckets.
---@field maxExtract number The amount of the fluid one transfer would extract now, in millibuckets.
