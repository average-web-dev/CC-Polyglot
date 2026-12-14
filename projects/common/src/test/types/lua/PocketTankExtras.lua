---@meta

---Pumping and pouring with an item with fluids equipped on a pocket computer (a tank), at the block the player carrying it looks at, within their reach: as with a bucket in their hand, done by the player themself (their protection and game mode apply).
---@class PocketTankExtras
local PocketTankExtras = {}

---Pump fluid in from what the player looks at, as an empty bucket would: a tank or cauldron, or a source block of the world (a whole bucket, 1000 mB, which needs room for 1000 mB).
---@param limit? number
---@return number
function PocketTankExtras:pump(limit) end

---Pour fluid out into what the player looks at, as a full bucket would: into a tank or cauldron, or as a source block into the world (a whole bucket, 1000 mB: into the block looked at if it can be waterlogged, else in front of its face; water evaporates in the Nether).
---@param limit? number
---@param fluid? string
---@return number
function PocketTankExtras:pour(limit, fluid) end
