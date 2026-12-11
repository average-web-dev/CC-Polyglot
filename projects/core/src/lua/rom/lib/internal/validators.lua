-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- Argument checks of the ROM (internal/validators.ts in Lua): each raises the error of internal/errors, about the
--- function that called the validator.

local errors = require("internal/errors")

local validators = {}

local function check(kind, value, name)
    if type(value) ~= kind then errors.raise(errors.invalidArgType(name, kind, value, 3)) end
end

function validators.validateString(value, name) check("string", value, name) end
function validators.validateNumber(value, name) check("number", value, name) end
function validators.validateBoolean(value, name) check("boolean", value, name) end
function validators.validateFunction(value, name) check("function", value, name) end
function validators.validateTable(value, name) check("table", value, name) end

--- An integer, optionally between `min` and `max`.
function validators.validateInteger(value, name, min, max)
    check("number", value, name)
    if value % 1 ~= 0 then errors.raise(errors.outOfRange(name, "an integer", value, 2)) end
    if (min ~= nil and value < min) or (max ~= nil and value > max) then
        local range = min ~= nil and max ~= nil and ">= " .. min .. " && <= " .. max
            or min ~= nil and ">= " .. min or "<= " .. max
        errors.raise(errors.outOfRange(name, range, value, 2))
    end
end

--- One of `choices` (a list).
function validators.validateOneOf(value, name, choices)
    for _, choice in ipairs(choices) do if value == choice then return end end
    local shown = {}
    for i, choice in ipairs(choices) do shown[i] = type(choice) == "string" and "'" .. choice .. "'" or tostring(choice) end
    errors.raise(errors.invalidArgValue(name, value, "must be one of: " .. table.concat(shown, ", "), 2))
end

return validators
