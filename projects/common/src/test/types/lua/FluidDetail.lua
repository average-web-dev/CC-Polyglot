---@meta

---Full information about a fluid.
---@class FluidDetail
---@field name string The fluid id, e.g. "minecraft:water".
---@field amount number The amount of fluid, in millibuckets.
---@field tags table<string, true> Every tag id the fluid has.
---@field [string] any Fields added by other mods' detail providers.
