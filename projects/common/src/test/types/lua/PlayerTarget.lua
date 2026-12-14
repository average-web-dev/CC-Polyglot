---@meta

---What the player looks at.
---@class PlayerTarget
---@field kind "block"|"entity" "block" or "entity".
---@field distance number How far the point looked at is from the player's eyes, in blocks.
---@field vector LookVector From the player's eyes to the point looked at, in blocks: its length is distance.
---@field face? string The side of the block looked at ("north", "up", …); only for a block.
---@field block? BlockDetail The block's details; only for a block.
---@field entity? EntityDetail The entity's details; only for an entity.
