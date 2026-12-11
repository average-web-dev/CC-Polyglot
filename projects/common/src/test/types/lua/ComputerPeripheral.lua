---@meta

---A computer or turtle wrapped as a peripheral.
---@class ComputerPeripheral: IPeripheral
---@field type "computer"
local ComputerPeripheral = {}

---Turn the other computer on.
function ComputerPeripheral:turnOn() end

---Shutdown the other computer.
function ComputerPeripheral:shutdown() end

---Reboot or turn on the other computer.
function ComputerPeripheral:reboot() end

---Get the other computer's ID.
---@return number
function ComputerPeripheral:getID() end

---Determine if the other computer is on.
---@return boolean
function ComputerPeripheral:isOn() end

---Get the other computer's label.
---@return string|nil
function ComputerPeripheral:getLabel() end
