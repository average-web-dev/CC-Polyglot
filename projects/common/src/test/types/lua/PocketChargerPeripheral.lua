---@meta

---A charger on a pocket computer.
---@class PocketChargerPeripheral: IPeripheral
---@field type "charger"
local PocketChargerPeripheral = {}

---Charge an item of the carrying player from the pocket computer's energy item.
---@param slot number Counts from 1.
---@param limit? number
---@return number
function PocketChargerPeripheral:chargePlayerItem(slot, limit) end

---Take energy from an item of the carrying player into the pocket computer's energy item.
---@param slot number Counts from 1.
---@param limit? number
---@return number
function PocketChargerPeripheral:dischargePlayerItem(slot, limit) end

---Charge the items in the carrying player's hands every tick, as much as they and the pocket computer's energy item allow.
---@param enabled boolean
function PocketChargerPeripheral:setAutoCharge(enabled) end

---Whether the items in the carrying player's hands are charged every tick.
---@return boolean
function PocketChargerPeripheral:isAutoCharge() end
