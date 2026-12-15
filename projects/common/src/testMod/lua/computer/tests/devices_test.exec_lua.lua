-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of devices_test.exec.ts: commands and commands/async on a command computer (Lua has no spawn, L7).

local commands = require("commands")
local commandsAsync = require("commands/async")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local function check(value, message)
    if not value then error(message, 2) end
end

local function failure(fn, ...)
    local ok, err = pcall(fn, ...)
    check(not ok, "expected an error")
    return err
end

-- exec: the output, or an error object with the command's messages.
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
