-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `fs/async`: `fs` in a task (Q22 / Q24 of 20.L, JS's `fs/promises`): each operation waits for the callback form
--- and returns its value, or raises its error; other tasks run meanwhile.

local fs = require("fs")
local async = require("internal/async")

local M = {}

--- The value of an error-first callback's arguments, or their error raised.
local function settled(err, ...)
    if err ~= nil then error(err, 0) end
    return ...
end

for _, name in ipairs({
    "access", "appendFile", "copyFile", "cp", "lstat", "mkdir", "readdir", "readFile", "realpath", "rename", "rm",
    "rmdir", "stat", "unlink", "writeFile",
}) do
    local fn = fs[name]
    M[name] = function(...)
        return settled(async.await(select("#", ...) + 1, fn, ...))
    end
end

function M.exists(path)
    return async.await(2, fs.exists, path)
end

M.getDrive = fs.getDrive
M.getCapacity = fs.getCapacity
M.getFreeSpace = fs.getFreeSpace
M.isReadOnly = fs.isReadOnly
M.constants = fs.constants

return M
