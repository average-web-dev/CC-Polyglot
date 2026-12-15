-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CraftOS on a command computer (20.3 E): CC's commands API (CC's own commands.lua) over CraftOS's native layer.
-- exec's three values, a failed command as false and its messages, the generated helpers, execAsync with CC's
-- task_complete and commands.async, the block position and block info in CC's form; none of our own functions.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/commands.lua", [=[
local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local ok, output, affected = commands.exec("time query daytime")
eq(true, ok, "exec succeeds")
eq("table", type(output), "the messages as a table")
eq("string", type(output[1] and output[1]:match("^The time is %d+$")), "the message: " .. tostring(output[1]))
eq(1, affected, "affected")

local failed, messages, none = commands.exec("nosuchcommand")
eq(false, failed, "a failed command")
eq("string", type(messages[1] and messages[1]:match("^Unknown or incomplete command")), "its message")
eq(0, none, "nothing affected")

eq(true, (commands.time("query", "daytime")), "a generated helper")
eq(false, pcall(commands.exec), "exec needs a command")

local id = commands.execAsync("time query daytime")
eq("number", type(id), "a task id")
local event, task, success, asyncOk, asyncOutput = os.pullEvent("task_complete")
eq(id, task, "task_complete's id")
eq(true, success, "the task ran")
eq(true, asyncOk, "the command succeeded")
eq("string", type(asyncOutput[1]), "the task's messages")
local helperId = commands.async.time("query", "daytime")
eq(id + 1, helperId, "an async helper")
local _, helperTask = os.pullEvent("task_complete")
eq(helperId, helperTask, "the async helper's task")

local found = false
for _, name in ipairs(commands.list()) do found = found or name == "time" end
eq(true, found, "list")

local x, y, z = commands.getBlockPosition()
local info = commands.getBlockInfo(x, y, z)
eq("cc_polyglot:computer_command", info.name, "the block at the position")
eq("north", info.state.facing, "the block's state")
eq("table", type(info.tags), "tags")
eq("table", type(info.nbt), "the block entity's data")
eq(1, #commands.getBlockInfos(x, y, z, x, y, z), "getBlockInfos")

eq(nil, commands.native.getDimension, "not CC's")
eq(nil, commands.native.getEntities, "not CC's")
print("commands ok")
]=])

local pipe = assert(io.popen("craftos -s /commands.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("commands ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
