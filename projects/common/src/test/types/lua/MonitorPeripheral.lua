---@meta

---Monitors are a block which act as a terminal, displaying information on one side.
---@class MonitorPeripheral: IPeripheral
---@field type "monitor"
local MonitorPeripheral = {}

---Set the scale of this monitor.
---@param scale number
function MonitorPeripheral:setTextScale(scale) end

---Get the monitor's current text scale.
---@return number
function MonitorPeripheral:getTextScale() end

---The TTY of this monitor: text and ANSI escape sequences written to its stdout appear on the monitor, and touches arrive in its stdin as mouse input once a program asks for it (ESC [ ? 1000 h).
---@return TtyHandle
function MonitorPeripheral:getTty() end
