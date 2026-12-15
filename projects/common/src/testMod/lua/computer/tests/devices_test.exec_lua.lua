-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of devices_test.exec.ts: commands and commands/async on a command computer. Lua has no spawn (L7):
-- commands/async's exec in a task is its form, so the process's other tasks go on while a command runs.

local commands = require("commands")
local commandsAsync = require("commands/async")
local async = require("internal/async")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local function check(value, message)
    if not value then error(message, 2) end
end

local function failure(fn, ...)
    local result, err = fn(...)
    check(result == nil and err ~= nil, "expected nil and an error")
    return err
end

-- exec: the output, or nil and an error object with the command's messages.
local query = commands.exec("time query daytime")
check(query.stdout:match("^The time is %d+\n$"), "stdout: " .. query.stdout)
eq("", query.stderr)
eq(1, query.affected)

local err = failure(commands.exec, "nosuchcommand")
eq("ERR_COMMAND_FAILED", err.code)
eq("nosuchcommand", err.command)
eq("", err.stdout)
check(err.stderr:find("^Unknown or incomplete command"), "stderr: " .. err.stderr)
eq(1, err.status)
eq(0, err.affected)

-- list: every command, from 1.
local found = false
for _, name in ipairs(commands.list()) do found = found or name == "time" end
check(found, "every command is listed")

-- commands/async: the same in a task.
local promised = commandsAsync.exec("time query daytime")
check(promised.stdout:find("^The time is"), "async: " .. promised.stdout)
local rejected = failure(commandsAsync.exec, "nosuchcommand")
eq("ERR_COMMAND_FAILED", rejected.code)
eq("nosuchcommand", rejected.command)
check(rejected.stderr:find("^Unknown or incomplete command"), "async stderr: " .. rejected.stderr)
eq(1, rejected.status)
eq(0, rejected.affected)

-- What spawn gives JS: another task runs while a command waits for the server's main thread.
local order = {}
local command = async.run(function()
    local result = commandsAsync.exec("time query daytime")
    order[#order + 1] = "command"
    return result
end)
local other = async.run(function() order[#order + 1] = "other" end)
local result = async.await(command)
async.await(other)
eq("other,command", table.concat(order, ","))
eq(1, result.affected)
