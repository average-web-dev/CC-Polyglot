-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `commands/async`: the forms of `commands` that wait in a task (commands/promises.ts in Lua): the process's other
--- tasks go on while the command runs on the server's main thread.

local native = require("internal/commands")
local loop = require("internal/loop")
local async = require("internal/async")

local M = {}

local EXPECTED = { ERR_COMMAND_FAILED = true, ERR_COMMANDS_DISABLED = true }

local function settled(err, ...)
    if err ~= nil then error(err, 0) end
    return ...
end

--- Run a command, waiting in the task: what it printed, or nil and the error, as `commands.exec`.
function M.exec(command)
    local err, result = async.await(1, loop.call, native.exec, command)
    if err == nil then return result end
    if type(err) == "table" and EXPECTED[err.code] then return nil, err end
    error(err, 0)
end

for _, name in ipairs({ "getBlockInfo", "getBlockInfos", "getBlockPosition", "getDimension", "getEntities", "list" }) do
    local fn = native[name]
    -- loop.call takes the callback first.
    M[name] = function(...) return settled(async.await(1, loop.call, fn, ...)) end
end

return M
