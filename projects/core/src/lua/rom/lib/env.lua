-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `env`: the program's own variables, apart from `process.env` (env.ts in Lua).

local validators = require("internal/validators")

local vars = {}
local env = {}

--- A variable's value, or nil if it is not set.
function env.get(name)
    validators.validateString(name, "name")
    return vars[name]
end

--- Set (or overwrite) a variable.
function env.set(name, value)
    validators.validateString(name, "name")
    validators.validateString(value, "value")
    vars[name] = value
end

--- Remove a variable.
function env.unset(name)
    validators.validateString(name, "name")
    vars[name] = nil
end

--- Whether a variable is set.
function env.has(name)
    validators.validateString(name, "name")
    return vars[name] ~= nil
end

--- A copy of every variable.
function env.all()
    local out = {}
    for k, v in pairs(vars) do out[k] = v end
    return out
end

return env
