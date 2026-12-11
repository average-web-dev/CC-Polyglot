-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta env

---The program's own variables, apart from `process.env`.
---@class EnvModule
local env = {}

---A variable's value, or nil if it is not set.
---@param name string
---@return string|nil
function env.get(name) end

---Set (or overwrite) a variable.
---@param name string
---@param value string
function env.set(name, value) end

---Remove a variable.
---@param name string
function env.unset(name) end

---Whether a variable is set.
---@param name string
---@return boolean
function env.has(name) end

---A copy of every variable.
---@return table<string, string>
function env.all() end

return env
