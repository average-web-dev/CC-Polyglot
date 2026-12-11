---@meta

---The redstone relay is a peripheral that allows reading and outputting redstone signals.
---@class RedstoneRelayPeripheral: IPeripheral
---@field type "redstone_relay"
local RedstoneRelayPeripheral = {}

---Turn the redstone signal of a specific side on or off.
---@param side ComputerSide
---@param on boolean
function RedstoneRelayPeripheral:setOutput(side, on) end

---Get the current redstone output of a specific side.
---@param side ComputerSide
---@return boolean
function RedstoneRelayPeripheral:getOutput(side) end

---Get the current redstone input of a specific side.
---@param side ComputerSide
---@return boolean
function RedstoneRelayPeripheral:getInput(side) end

---Set the redstone signal strength for a specific side.
---@param side ComputerSide
---@param value number
function RedstoneRelayPeripheral:setAnalogOutput(side, value) end

---Set the redstone signal strength for a specific side.
---@param side ComputerSide
---@param value number
function RedstoneRelayPeripheral:setAnalogueOutput(side, value) end

---Get the redstone output signal strength for a specific side.
---@param side ComputerSide
---@return number
function RedstoneRelayPeripheral:getAnalogOutput(side) end

---Get the redstone output signal strength for a specific side.
---@param side ComputerSide
---@return number
function RedstoneRelayPeripheral:getAnalogueOutput(side) end

---Get the redstone input signal strength for a specific side.
---@param side ComputerSide
---@return number
function RedstoneRelayPeripheral:getAnalogInput(side) end

---Get the redstone input signal strength for a specific side.
---@param side ComputerSide
---@return number
function RedstoneRelayPeripheral:getAnalogueInput(side) end

---Turn channels of the bundled cable output on a specific side on or off: the channels named in states change, the others stay as they are.
---@param side ComputerSide
---@param states any
function RedstoneRelayPeripheral:setBundledOutput(side, states) end

---Turn all 16 channels of the bundled cable output on a specific side on or off.
---@param side ComputerSide
---@param on boolean
function RedstoneRelayPeripheral:setAllBundledOutput(side, on) end

---Get the bundled cable output for a specific side.
---@param side ComputerSide
---@return table<string, boolean>
function RedstoneRelayPeripheral:getBundledOutput(side) end

---Get the bundled cable input for a specific side.
---@param side ComputerSide
---@return table<string, boolean>
function RedstoneRelayPeripheral:getBundledInput(side) end
