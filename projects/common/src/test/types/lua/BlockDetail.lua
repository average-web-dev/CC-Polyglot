---@meta

---Information about a block in the world (turtle.inspect(), commands.getBlockInfo()).
---@class BlockDetail
---@field name string The block id, e.g. "minecraft:oak_log".
---@field state table<string, any> The block state's properties, e.g. { axis: "x" }: strings, numbers or booleans.
---@field tags? table<string, true> Every tag id the block has; only in the full details.
---@field mapColor? number The block's map colour, if it has one; only in the full details.
---@field mapColour? number The same as mapColor.
---@field [string] any Fields added by other mods' detail providers.
