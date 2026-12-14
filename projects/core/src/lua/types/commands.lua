-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta commands

---@class CommandsModule
local commands = {}

---The error `exec` raises: "ERR_COMMAND_FAILED" when the command ran and failed (with its output),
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

---Run a command without waiting for it, like child_process's `spawn`: its output and end come as events.
---@param command string
---@return commands.CommandProcess
function commands.spawn(command) end

---What a spawned command printed on one stream: its whole text as one "data" chunk, then "end".
---@class commands.CommandOutputStream
local CommandOutputStream = {}

---Add a listener: "data" (chunk) or "end".
---@param event string
---@param listener fun(...: any)
---@return commands.CommandOutputStream self
function CommandOutputStream:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return commands.CommandOutputStream self
function CommandOutputStream:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return commands.CommandOutputStream self
function CommandOutputStream:off(event, listener) end

---A command started with `spawn`, shaped like child_process's ChildProcess. A command runs completely within one
---server tick, so its output arrives at once, followed by "exit" and "close" (code 0, or 1 when it failed). "error"
---when it could not run at all (`ERR_COMMANDS_DISABLED`).
---@class commands.CommandProcess
---@field command string
---@field stdout commands.CommandOutputStream
---@field stderr commands.CommandOutputStream
---@field exitCode integer|nil
---@field affected integer|nil The number of objects the command affected, once it exited.
local CommandProcess = {}

---Add a listener: "exit" / "close" (code, signal), "error" (error).
---@param event string
---@param listener fun(code: integer, signal: nil)|fun(error: CommandError)
---@return commands.CommandProcess self
function CommandProcess:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(code: integer, signal: nil)|fun(error: CommandError)
---@return commands.CommandProcess self
function CommandProcess:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return commands.CommandProcess self
function CommandProcess:off(event, listener) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function CommandProcess:emit(event, ...) end

return commands
