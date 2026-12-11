---@meta

---This peripheral allows you to interact with command blocks.
---@class CommandBlockPeripheral: IPeripheral
---@field type "command"
local CommandBlockPeripheral = {}

---Get the command this command block will run.
---@return string
function CommandBlockPeripheral:getCommand() end

---Set the command block's command.
---@param command string
function CommandBlockPeripheral:setCommand(command) end

---Execute the command block once.
---@return boolean
---@return string|nil
function CommandBlockPeripheral:runCommand() end
