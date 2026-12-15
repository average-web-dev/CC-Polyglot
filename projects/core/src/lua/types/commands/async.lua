-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta commands/async

---The forms of `commands` that wait in a task: the process's other tasks go on while the command runs.
---@class CommandsAsyncModule
local commands = {}

---Execute a specific command, waiting in the task, and return what it printed, or nil and the error when it failed or
---command computers are disabled.
---@param command string
---@return CommandOutput|nil
---@return CommandError|nil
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
---@return BlockInfo[]
function commands.getBlockInfos(minX, minY, minZ, maxX, maxY, maxZ, dimension) end

---Get some basic information about a block.
---@param x number
---@param y number
---@param z number
---@param dimension? string
---@return BlockInfo
function commands.getBlockInfo(x, y, z, dimension) end

---Get all entities matching the given selector.
---@param selector string
---@return EntityDetail[]
function commands.getEntities(selector) end

return commands
