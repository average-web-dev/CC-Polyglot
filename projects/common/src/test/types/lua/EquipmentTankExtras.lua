---@meta

---The turtle's verbs of an item with fluids equipped on it (a tank): it pumps fluids from the world, from tanks and cauldrons in front of, above or below the turtle, and from buckets and other fluid containers in the turtle's inventory; it pours them back the same ways, and burns fuel fluids (lava) in the turtle's burner.
---@class EquipmentTankExtras
local EquipmentTankExtras = {}

---Pump fluid in from the block in front of the turtle: a tank or cauldron, or a source block of the world (a whole bucket, 1000 mB, which needs room for 1000 mB).
---@param limit? number
---@return number
function EquipmentTankExtras:pump(limit) end

---Pump fluid in from the block above the turtle.
---@param limit? number
---@return number
function EquipmentTankExtras:pumpUp(limit) end

---Pump fluid in from the block below the turtle.
---@param limit? number
---@return number
function EquipmentTankExtras:pumpDown(limit) end

---Pour fluid out into the block in front of the turtle: into a tank or cauldron, or as a source block into the world (a whole bucket, 1000 mB, following the rules of a bucket: it waterlogs, and water evaporates in the Nether).
---@param limit? number
---@param fluid? string
---@return number
function EquipmentTankExtras:pour(limit, fluid) end

---Pour fluid out into the block above the turtle.
---@param limit? number
---@param fluid? string
---@return number
function EquipmentTankExtras:pourUp(limit, fluid) end

---Pour fluid out into the block below the turtle.
---@param limit? number
---@param fluid? string
---@return number
function EquipmentTankExtras:pourDown(limit, fluid) end

---Fill an item in the turtle's inventory from this tank: an empty bucket becomes a water bucket, an item tank takes what fits.
---@param slot? number Counts from 1.
---@param limit? number
---@return number
function EquipmentTankExtras:fill(slot, limit) end

---Drain an item in the turtle's inventory into this tank: a water bucket becomes an empty bucket.
---@param slot? number Counts from 1.
---@param limit? number
---@return number
function EquipmentTankExtras:drain(slot, limit) end

---Burn fluid from this tank in the turtle's burner, as one flame: the fluid is drained at once, as a bucket in the burner burns, and its energy comes in over time at the turtle's burn rate.
---@param mb? number
---@param fluid? string
---@return number
function EquipmentTankExtras:burn(mb, fluid) end

---Let this tank feed the turtle's burner, or stop it.
---@param on boolean
function EquipmentTankExtras:feedBurner(on) end
