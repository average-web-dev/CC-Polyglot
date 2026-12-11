---@meta

---Modems allow you to send messages between computers over long distances.
---@class ModemPeripheral: IPeripheral
---@field type "modem"
local ModemPeripheral = {}

---Open a channel on a modem.
---@param channel number
function ModemPeripheral:open(channel) end

---Check if a channel is open.
---@param channel number
---@return boolean
function ModemPeripheral:isOpen(channel) end

---Close an open channel, meaning it will no longer receive messages.
---@param channel number
function ModemPeripheral:close(channel) end

---Close all open channels.
function ModemPeripheral:closeAll() end

---Sends a modem message on a certain channel.
---@param channel number
---@param replyChannel number
---@param payload any
function ModemPeripheral:transmit(channel, replyChannel, payload) end

---Determine if this is a wired or wireless modem.
---@return boolean
function ModemPeripheral:isWireless() end
