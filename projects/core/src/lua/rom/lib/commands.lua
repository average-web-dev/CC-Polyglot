-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `commands`: the command computer's server commands (commands.ts in Lua), around the native `internal/commands`.
--- `exec` blocks the process until the command ran (on the server's main thread); `commands/async` has the forms that
--- wait in a task, so the process's other tasks go on (Lua has no event form, L7). A command that fails, or a server
--- that disabled command computers, is something a program must expect: `exec` gives nil and the error (Q1).

local native = require("internal/commands")

local commands = {}
for _, name in ipairs({ "getBlockInfo", "getBlockInfos", "getBlockPosition", "getDimension", "getEntities", "list" }) do
    commands[name] = native[name]
end

local EXPECTED = { ERR_COMMAND_FAILED = true, ERR_COMMANDS_DISABLED = true }

--- Run a command: what it printed, or nil and the error (`ERR_COMMAND_FAILED` with its messages,
--- `ERR_COMMANDS_DISABLED`).
function commands.exec(command)
    local ok, result = pcall(native.exec, command)
    if ok then return result end
    if type(result) == "table" and EXPECTED[result.code] then return nil, result end
    error(result, 0)
end

return commands
