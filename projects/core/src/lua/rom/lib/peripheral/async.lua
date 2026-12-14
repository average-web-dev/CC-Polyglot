-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `peripheral/async`: the forms of `peripheral` that wait in a task (peripheral/promises.ts in Lua). A method that runs
--- on the server's main thread lets the process's other tasks go on meanwhile.

local native = require("internal/peripheral")
local peripheral = require("peripheral")
local loop = require("internal/loop")
local async = require("internal/async")

local M = {}

local function settled(err, ...)
    if err ~= nil then error(err, 0) end
    return ...
end

local function idOf(idOrPath)
    local info = peripheral.get(idOrPath)
    return info and info.id or idOrPath
end

--- Call the native `name` with the device's id first, waiting in the task.
local function waiting(name)
    local fn = native[name]
    return function(idOrPath, ...)
        -- loop.call takes the callback first.
        return settled(async.await(1, loop.call, fn, idOf(idOrPath), ...))
    end
end

M.getNames = peripheral.getNames
M.getDeviceOn = peripheral.getDeviceOn
for _, name in ipairs({ "getUuid", "isPresent", "getType", "hasType", "getMethods", "call" }) do
    M[name] = waiting(name)
end
M.list = peripheral.list
M.get = peripheral.get

return M
