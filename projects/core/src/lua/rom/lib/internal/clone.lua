-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- Copies of Lua values: `deepcopy` (util.deepcopy, after vim.deepcopy and Penlight's tablex.deepcopy) and `data`,
--- the copy another program or computer gets of a value sent to it (dgram, the bus): JS's structured clone in Lua.

local errors = require("internal/errors")
local json = require("json")

local M = {}

--- json's sentinels are values, not tables to copy: a copy of json.null must still be json.null.
local function sentinel(value)
    return value == json.null or value == json.empty_array
end

local function deepcopy(value, copies)
    if type(value) ~= "table" or sentinel(value) then return value end
    local done = copies[value]
    if done ~= nil then return done end
    local copy = {}
    copies[value] = copy
    for k, v in pairs(value) do copy[deepcopy(k, copies)] = deepcopy(v, copies) end
    return setmetatable(copy, getmetatable(value))
end

--- A deep copy of `value`: tables are copied with their keys, values and metatables; a table reached twice (also
--- through a cycle) is copied once; functions, coroutines and userdata are kept as they are.
function M.deepcopy(value)
    return deepcopy(value, {})
end

local function cloneError(message)
    return errors.new("DataCloneError", "ERR_DATA_CLONE", message, 3)
end

local function data(value, seen)
    local kind = type(value)
    if kind == "nil" or kind == "boolean" or kind == "number" or kind == "string" or sentinel(value) then return value end
    if kind ~= "table" then errors.raise(cloneError("a " .. kind .. " could not be cloned")) end
    if seen[value] then errors.raise(cloneError("a table that contains itself could not be cloned")) end
    seen[value] = true
    local copy = {}
    for k, v in pairs(value) do copy[data(k, seen)] = data(v, seen) end
    seen[value] = nil
    return setmetatable(copy, getmetatable(value) == json.array_mt and json.array_mt or nil)
end

--- The copy of `value` another program gets: plain data only (nil, booleans, numbers, strings, tables of them), no
--- metatables except json's array marker. A function, coroutine or userdata, or a table that contains itself, raises
--- a DataCloneError (`ERR_DATA_CLONE`).
function M.data(value)
    return data(value, {})
end

return M
