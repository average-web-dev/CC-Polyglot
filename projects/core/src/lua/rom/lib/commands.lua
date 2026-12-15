-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `commands`: the command computer's server commands (commands.ts in Lua), around the native `internal/commands`.
--- `exec` blocks the process until the command ran (on the server's main thread); `commands/async` has the forms that
--- wait in a task, so the process's other tasks go on (Lua has no event form, L7).

local native = require("internal/commands")

local commands = {}
for _, name in ipairs({ "exec", "getBlockInfo", "getBlockInfos", "getBlockPosition", "getDimension", "getEntities", "list" }) do
    commands[name] = native[name]
end

return commands
