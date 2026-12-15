-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta commands

---@class CommandsModule
local commands = {}

---The error `exec` gives (after nil): "ERR_COMMAND_FAILED" when the command ran and failed (with its output),
---"ERR_COMMANDS_DISABLED" when the server disabled command computers.
---@class CommandError
---@field name string "Error".
---@field code "ERR_COMMAND_FAILED"|"ERR_COMMANDS_DISABLED"
---@field command string The command (ERR_COMMAND_FAILED only, as the fields below).
---@field stdout string The command's messages, every line ending with a newline.
---@field stderr string The command's error messages, in the same form.
---@field status integer 1, as the exit code of a failed program (`spawn`'s `exitCode`).
---@field affected integer
---@field message string
---@field traceback string Where it was raised.

---BlockDetail plus the block entity's data, as `getBlockInfo` returns it.
---@class BlockInfo: BlockDetail
---@field name string The block id, e.g. "minecraft:oak_log".
---@field state table<string, any> The block state's properties: strings, numbers or booleans.
---@field tags? table<string, true> Every tag id the block has.
---@field mapColor? number The block's map colour, if it has one.
---@field mapColour? number The same as mapColor.
---@field nbt? table<string, any> The block entity's NBT, if the block has one.

---Execute a specific command and return what it printed, or nil and the error when it failed or command computers
---are disabled.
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
