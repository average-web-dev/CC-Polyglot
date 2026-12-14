-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of devices_test.exec.ts: commands, commands/async and spawn on a command computer.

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

-- spawn: the output as events, then exit and close.
local function spawned(command)
    local child = commands.spawn(command)
    local events, out, errText = {}, "", ""
    child.stdout:on("data", function(chunk) out = out .. chunk end)
    child.stdout:on("end", function() events[#events + 1] = "stdout end" end)
    child.stderr:on("data", function(chunk) errText = errText .. chunk end)
    child.stderr:on("end", function() events[#events + 1] = "stderr end" end)
    child:on("exit", function(code) events[#events + 1] = "exit " .. code end)
    async.await(1, function(done) child:on("close", done) end)
    events[#events + 1] = "close " .. child.exitCode
    return table.concat(events, ","), out, errText, child
end

local events, out, _, child = spawned("time query daytime")
eq("stdout end,stderr end,exit 0,close 0", events)
check(out:find("^The time is"), "spawn stdout: " .. out)
eq(0, child.exitCode)
eq(1, child.affected)

local failedEvents, _, failedErr, failedChild = spawned("nosuchcommand")
eq("stdout end,stderr end,exit 1,close 1", failedEvents)
check(failedErr:find("^Unknown or incomplete command"), "spawn stderr: " .. failedErr)
eq(0, failedChild.affected)
