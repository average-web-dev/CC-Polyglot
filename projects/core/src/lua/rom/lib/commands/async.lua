-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `commands/async`: the forms of `commands` that wait in a task (commands/promises.ts in Lua): the process's other
--- tasks go on while the command runs on the server's main thread.

local native = require("internal/commands")
local loop = require("internal/loop")
local async = require("internal/async")

local M = {}

local function settled(err, ...)
    if err ~= nil then error(err, 0) end
    return ...
end

for _, name in ipairs({ "exec", "getBlockInfo", "getBlockInfos", "getBlockPosition", "getDimension", "getEntities", "list" }) do
    local fn = native[name]
    -- loop.call takes the callback first.
    M[name] = function(...) return settled(async.await(1, loop.call, fn, ...)) end
end

return M
