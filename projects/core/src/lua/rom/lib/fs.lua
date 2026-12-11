-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `fs`: Node's file system module (fs.ts in Lua), around the native `internal/fs`. Every operation comes as
--- `fooSync` (blocks the process, raises) and `foo(…, callback)` (Node's error-first callback, later); `fs/async`
--- has the forms that wait in a task. The CC extensions (`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`) are
--- here too.

local native = require("internal/fs")
local loop = require("internal/loop")
local validators = require("internal/validators")

local fs = {}

--- The callback form of `name`: the last argument is `callback(err)` / `callback(nil, value)`; `exists` calls
--- `callback(boolean)`.
local function callbackForm(name, existsStyle)
    local fn = native[name]
    return function(...)
        local n = select("#", ...)
        local callback = select(n, ...)
        validators.validateFunction(callback, "cb")
        local args = table.pack(...)
        if existsStyle then
            loop.call(function(err, value) callback(err == nil and value == true) end, fn, table.unpack(args, 1, n - 1))
        else
            loop.call(callback, fn, table.unpack(args, 1, n - 1))
        end
    end
end

for _, name in ipairs({
    "access", "appendFile", "copyFile", "cp", "lstat", "mkdir", "readdir", "readFile", "realpath", "rename", "rm",
    "rmdir", "stat", "unlink", "writeFile",
}) do
    fs[name .. "Sync"] = native[name]
    fs[name] = callbackForm(name, false)
end
fs.existsSync = native.exists
fs.exists = callbackForm("exists", true)

fs.getDrive = native.getDrive
fs.getCapacity = native.getCapacity
fs.getFreeSpace = native.getFreeSpace
fs.isReadOnly = native.isReadOnly

--- Access modes and copy flags (`fs.constants.F_OK`, `fs.constants.COPYFILE_EXCL`, …).
fs.constants = native.constants
fs.F_OK = native.F_OK
fs.R_OK = native.R_OK
fs.W_OK = native.W_OK
fs.X_OK = native.X_OK

return fs
