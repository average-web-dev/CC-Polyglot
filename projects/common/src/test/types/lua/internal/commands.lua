---@meta internal/commands

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---@class CommandAPI
local commands = {}

---Execute a specific command and return what it printed.
---@param command string
---@return CommandOutput
function commands.exec(command) end

---List all available commands which the computer has permission to execute.
---@param ... string
---@return string[]
function commands.list(...) end

---Get the name of the dimension the current command computer is in, such as minecraft:overworld.
---@return string
function commands.getDimension() end

---Get the position of the current command computer.
---@return BlockPosition
function commands.getBlockPosition() end

---Get information about a range of blocks.
---@param minX number
---@param minY number
---@param minZ number
---@param maxX number
---@param maxY number
---@param maxZ number
---@param dimension? string
---@return any[]
function commands.getBlockInfos(minX, minY, minZ, maxX, maxY, maxZ, dimension) end

---Get some basic information about a block.
---@param x number
---@param y number
---@param z number
---@param dimension? string
---@return any
function commands.getBlockInfo(x, y, z, dimension) end

---Get all entities matching the given selector.
---@param selector string
---@return EntityDetail[]
function commands.getEntities(selector) end

return commands
