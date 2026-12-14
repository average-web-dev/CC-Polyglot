-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `commands`: the command computer's server commands (commands.ts in Lua), around the native `internal/commands`.
--- `exec` blocks the process until the command ran (on the server's main thread); `spawn` runs it as a process-like
--- object; `commands/async` has the forms that wait in a task.

local native = require("internal/commands")
local loop = require("internal/loop")
local events = require("events")
local validators = require("internal/validators")

local commands = {}
for _, name in ipairs({ "exec", "getBlockInfo", "getBlockInfos", "getBlockPosition", "getDimension", "getEntities", "list" }) do
    commands[name] = native[name]
end

local EventEmitter = events.EventEmitter
local SUCCESS = 0
local FAILED = "ERR_COMMAND_FAILED"

--- What a spawned command printed on one stream: its whole text as one "data" chunk, then "end".
local CommandOutputStream = setmetatable({}, { __index = EventEmitter })
CommandOutputStream.__index = CommandOutputStream


function CommandOutputStream._new()
    return setmetatable({ _events = {} }, CommandOutputStream)
end

function CommandOutputStream:_deliver(text)
    if text ~= "" then self:emit("data", text) end
    self:emit("end")
end

--- A command run by spawn(): "exit" and "close" with its exit code once it ran, after its output.
local CommandProcess = setmetatable({}, { __index = EventEmitter })
CommandProcess.__index = CommandProcess
commands.CommandProcess = CommandProcess

function CommandProcess._new(command)
    return setmetatable({
        _events = {}, command = command, stdout = CommandOutputStream._new(), stderr = CommandOutputStream._new(),
        exitCode = nil, affected = nil,
    }, CommandProcess)
end

function CommandProcess:_finish(code, output)
    self.exitCode = code
    self.affected = output.affected
    self.stdout:_deliver(output.stdout)
    self.stderr:_deliver(output.stderr)
    self:emit("exit", code, nil)
    self:emit("close", code, nil)
end

--- Run a command without waiting: its output arrives as events of the returned CommandProcess.
function commands.spawn(command)
    validators.validateString(command, "command")
    local child = CommandProcess._new(command)
    loop.call(function(err, output)
        if err == nil then
            child:_finish(SUCCESS, output)
        elseif type(err) == "table" and err.code == FAILED then
            child:_finish(err.status, err)
        else
            child:emit("error", err)
        end
    end, native.exec, command)
    return child
end

return commands
