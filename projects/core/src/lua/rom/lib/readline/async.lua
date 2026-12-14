-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `readline/async`: readline's Interface with a question() that waits in the task (readline/promises.ts in Lua).
---
--- ```lua
--- local rl = require("readline/async").createInterface({ input = process.stdin, output = process.stdout })
--- local name = rl:question("Name? ")
--- ```

local async = require("internal/async")
local errors = require("internal/errors")
local readline = require("readline")

local M = {}

local Interface = readline.Interface.extend()
M.Interface = Interface

--- An interface (`readline.Interface.new`) whose question() waits in the task.
function Interface.new(input, output, completer, terminal)
    return readline.Interface._new(Interface, input, output, completer, terminal)
end

--- Show `query` and wait in the task for the next line; raises an AbortError if the interface is closed meanwhile.
function Interface:question(query)
    if self.closed then errors.raise(errors.new("Error", "ERR_USE_AFTER_CLOSE", "readline was closed", 2)) end
    local answer, err = async.await(1, function(callback)
        local function onClose()
            callback(nil, errors.new("AbortError", "ABORT_ERR", "The question was aborted, as the interface was closed"))
        end
        self:once("close", onClose)
        self:_ask(query, function(line)
            self:off("close", onClose)
            callback(line)
        end, nil)
    end)
    if err ~= nil then errors.raise(err) end
    return answer
end

--- An interface (`Interface.new`).
function M.createInterface(input, output, completer, terminal)
    return readline.Interface._new(Interface, input, output, completer, terminal)
end

return M
