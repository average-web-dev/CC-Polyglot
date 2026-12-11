---@meta

---A compass equipped on a turtle or a pocket computer.
---@class CompassPeripheral: IPeripheral
---@field type "compass"
local CompassPeripheral = {}

---Where the compass points, as a direction of length 1 (never a position or a distance).
---@return DirectionVector|nil
function CompassPeripheral:getTarget() end
