---@meta

---A wired modem: a modem which also attaches the peripherals on its wired network to its computers.
---@class WiredModemPeripheral: IPeripheral
---@field type "modem"
local WiredModemPeripheral = {}

---Returns the network name of the current computer, if the modem is on.
---@return string|nil
function WiredModemPeripheral:getNameLocal() end

---Open a channel on a modem.
---@param channel number
function WiredModemPeripheral:open(channel) end

---Check if a channel is open.
---@param channel number
---@return boolean
function WiredModemPeripheral:isOpen(channel) end

---Close an open channel, meaning it will no longer receive messages.
---@param channel number
function WiredModemPeripheral:close(channel) end

---Close all open channels.
function WiredModemPeripheral:closeAll() end

---Sends a modem message on a certain channel.
---@param channel number
---@param replyChannel number
---@param payload any
function WiredModemPeripheral:transmit(channel, replyChannel, payload) end

---Determine if this is a wired or wireless modem.
---@return boolean
function WiredModemPeripheral:isWireless() end
