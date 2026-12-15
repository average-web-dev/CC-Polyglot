-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `readline/async`: readline's forms that wait in the task (readline/promises.ts in Lua's form): `readline` and an
--- Interface whose question() waits.
---
--- ```lua
--- local name, err = require("readline/async").readline("Name? ")
--- local rl = require("readline/async").createInterface({ input = process.stdin, output = process.stdout })
--- local answer = rl:question("Sure? ")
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

--- readline.readline, waiting in the task: the process's other tasks go on while the line is typed.
function M.readline(prompt, options)
    local list, journal = readline._readOptions(prompt or "", options)
    local rl = readline.Interface._new(readline.Interface, {
        input = process.stdin, output = process.stdout, prompt = prompt or "", history = list,
        completer = options and options.complete,
    })
    local newest = list[1]
    local settled = false
    local line, err = async.await(1, function(callback)
        local function settle(...)
            if settled then return end
            settled = true
            callback(...)
        end
        rl:on("line", function(text) settle(text) end)
        rl:on("SIGINT", function() settle(nil, readline._interrupted()) end)
        rl:on("close", function() settle(nil, errors.new("Error", "EOF", "The input ended")) end)
        rl:prompt()
        if options ~= nil and options.default ~= nil and options.default ~= "" then rl:write(options.default) end
        return { close = function() rl:close() end }
    end)
    settled = true
    rl:close()
    readline._remember(list, journal, newest, line)
    return line, err
end

return M
