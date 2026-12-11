-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- Node's util.parseArgs in Lua (internal/util/parse_args.ts): GNU-style options (`--name`, `--name=value`, `-n`,
--- `-n value`, `-nvalue`, short groups `-abc`), `--` ends the options, positionals in any order, `--no-name` with
--- allowNegative, tokens. A token's `index` counts from 1, as Lua's lists do.

local errors = require("internal/errors")

local M = {}

--- `level` as for errors.new, counted from the caller of parseError.
local function parseError(code, message, level)
    return errors.new("TypeError", code, message, level + 1)
end

local function longForShort(short, options)
    for name, option in pairs(options) do
        if option.short == short then return name end
    end
    return short
end

local function typeOf(name, options)
    local option = options[name]
    return option ~= nil and option.type or nil
end

local function startsWith(text, prefix)
    return string.sub(text, 1, #prefix) == prefix
end

local function isLoneShort(arg)
    return #arg == 2 and string.sub(arg, 1, 1) == "-" and string.sub(arg, 2, 2) ~= "-"
end

local function isLoneLong(arg)
    return #arg > 2 and startsWith(arg, "--") and not string.find(arg, "=", 4, true)
end

local function isLongAndValue(arg)
    return #arg > 2 and startsWith(arg, "--") and string.find(arg, "=", 4, true) ~= nil
end

local function isOptionLike(arg)
    return arg ~= nil and #arg > 1 and string.sub(arg, 1, 1) == "-"
end

local function isShortGroup(arg, options)
    if #arg <= 2 or string.sub(arg, 1, 1) ~= "-" or string.sub(arg, 2, 2) == "-" then return false end
    return typeOf(longForShort(string.sub(arg, 2, 2), options), options) ~= "string"
end

local function isShortAndValue(arg, options)
    if #arg <= 2 or string.sub(arg, 1, 1) ~= "-" or string.sub(arg, 2, 2) == "-" then return false end
    return typeOf(longForShort(string.sub(arg, 2, 2), options), options) == "string"
end

--- Split `args` into tokens: options (with the value a string option takes from the next argument), positionals and
--- the `--` terminator. Unknown options are tokens like any other (the caller decides about strictness).
function M.tokenize(args, options)
    local tokens = {}
    local index = 0
    local remaining = {}
    for i = 1, #args do remaining[i] = args[i] end
    local groupCount = 0
    while #remaining > 0 do
        local arg = table.remove(remaining, 1)
        local nextArg = remaining[1]
        if groupCount > 0 then groupCount = groupCount - 1 else index = index + 1 end

        if arg == "--" then
            tokens[#tokens + 1] = { kind = "option-terminator", index = index }
            for _, rest in ipairs(remaining) do
                index = index + 1
                tokens[#tokens + 1] = { kind = "positional", index = index, value = rest }
            end
            break
        elseif isLoneShort(arg) then
            local name = longForShort(string.sub(arg, 2, 2), options)
            local token = { kind = "option", name = name, rawName = arg, index = index }
            if typeOf(name, options) == "string" and nextArg ~= nil then
                token.value = table.remove(remaining, 1)
                token.inlineValue = false
                index = index + 1
            end
            tokens[#tokens + 1] = token
        elseif isShortGroup(arg, options) then
            local expanded = {}
            for i = 2, #arg do
                local short = string.sub(arg, i, i)
                if typeOf(longForShort(short, options), options) ~= "string" or i == #arg then
                    expanded[#expanded + 1] = "-" .. short
                else
                    expanded[#expanded + 1] = "-" .. string.sub(arg, i)
                    break
                end
            end
            for i = #expanded, 1, -1 do table.insert(remaining, 1, expanded[i]) end
            groupCount = #expanded
        elseif isShortAndValue(arg, options) then
            local short = string.sub(arg, 2, 2)
            tokens[#tokens + 1] = { kind = "option", name = longForShort(short, options), rawName = "-" .. short,
                index = index, value = string.sub(arg, 3), inlineValue = true }
        elseif isLoneLong(arg) then
            local name = string.sub(arg, 3)
            local token = { kind = "option", name = name, rawName = arg, index = index }
            if typeOf(name, options) == "string" and nextArg ~= nil then
                token.value = table.remove(remaining, 1)
                token.inlineValue = false
                index = index + 1
            end
            tokens[#tokens + 1] = token
        elseif isLongAndValue(arg) then
            local eq = string.find(arg, "=", 4, true)
            tokens[#tokens + 1] = { kind = "option", name = string.sub(arg, 3, eq - 1),
                rawName = string.sub(arg, 1, eq - 1), index = index, value = string.sub(arg, eq + 1), inlineValue = true }
        else
            tokens[#tokens + 1] = { kind = "positional", index = index, value = arg }
        end
    end
    return tokens
end

local function validateConfig(options)
    for name, option in pairs(options) do
        local where = "options." .. tostring(name)
        if type(option) ~= "table" then errors.raise(errors.invalidArgType(where, "table", option, 2)) end
        if option.type ~= "string" and option.type ~= "boolean" then
            errors.raise(errors.invalidArgValue(where .. ".type", option.type, "must be one of: 'string', 'boolean'", 2))
        end
        if option.short ~= nil then
            if type(option.short) ~= "string" then
                errors.raise(errors.invalidArgType(where .. ".short", "string", option.short, 2))
            end
            if #option.short ~= 1 then
                errors.raise(errors.invalidArgValue(where .. ".short", option.short, "must be a single character", 2))
            end
        end
        if option.multiple ~= nil and type(option.multiple) ~= "boolean" then
            errors.raise(errors.invalidArgType(where .. ".multiple", "boolean", option.multiple, 2))
        end
        if option.default ~= nil then
            local value, ok = option.default, false
            if option.multiple then
                ok = type(value) == "table"
                if ok then
                    for _, v in ipairs(value) do if type(v) ~= option.type then ok = false end end
                end
            else
                ok = type(value) == option.type
            end
            if not ok then
                errors.raise(errors.invalidArgType(where .. ".default",
                    option.multiple and "list of " .. option.type .. "s" or option.type, value, 2))
            end
        end
    end
end

--- `-f, --foo <value>` or `--foo`, as Node's messages show an option.
local function describeOption(name, options, valueHint)
    local option = options[name]
    local prefix = option ~= nil and option.short ~= nil and "-" .. option.short .. ", " or ""
    return "'" .. prefix .. "--" .. name .. (valueHint or "") .. "'"
end

local function checkToken(token, options, allowPositionals, allowNegative)
    local name = token.name
    local negated = allowNegative and startsWith(name, "no-") and typeOf(string.sub(name, 4), options) == "boolean"
    if options[name] == nil and not negated then
        local suggestion = allowPositionals
            and ". To specify a positional argument starting with a '-', place it at the end of the command after "
                .. "'--', as in '-- \"" .. token.rawName .. "\""
            or ""
        errors.raise(parseError("ERR_PARSE_ARGS_UNKNOWN_OPTION", "Unknown option '" .. token.rawName .. "'" .. suggestion, 2))
    end
    if negated then
        if token.inlineValue then
            errors.raise(parseError("ERR_PARSE_ARGS_INVALID_OPTION_VALUE",
                "Option " .. describeOption(string.sub(name, 4), options) .. " does not take an argument", 2))
        end
        return
    end
    local kind = options[name].type
    if kind == "string" and type(token.value) ~= "string" then
        errors.raise(parseError("ERR_PARSE_ARGS_INVALID_OPTION_VALUE",
            "Option " .. describeOption(name, options, " <value>") .. " argument missing", 2))
    end
    if kind == "string" and not token.inlineValue and isOptionLike(token.value) then
        local raw = token.rawName
        local hint = startsWith(raw, "--") and raw .. "=-XYZ" or "--" .. name .. "=-XYZ' or '" .. raw .. "-XYZ"
        errors.raise(parseError("ERR_PARSE_ARGS_INVALID_OPTION_VALUE",
            "Option '" .. raw .. "' argument is ambiguous.\nDid you forget to specify the option argument for '"
                .. raw .. "'?\nTo specify an option argument starting with a dash use '" .. hint .. "'.", 2))
    end
    if kind == "boolean" and token.value ~= nil then
        errors.raise(parseError("ERR_PARSE_ARGS_INVALID_OPTION_VALUE",
            "Option " .. describeOption(name, options) .. " does not take an argument", 2))
    end
end

--- Node's util.parseArgs: `{ values = { … }, positionals = { … }, tokens = { … }? }`.
function M.parseArgs(config)
    if config == nil then config = {} end
    if type(config) ~= "table" then errors.raise(errors.invalidArgType("config", "table", config)) end
    local args = config.args
    if args == nil then
        args = {}
        for i = 3, #process.argv do args[#args + 1] = process.argv[i] end
    elseif type(args) ~= "table" then
        errors.raise(errors.invalidArgType("args", "table", args))
    end
    local strict = config.strict ~= false
    local allowPositionals = config.allowPositionals
    if allowPositionals == nil then allowPositionals = not strict end
    local allowNegative = config.allowNegative == true
    local options = config.options or {}
    if type(options) ~= "table" then errors.raise(errors.invalidArgType("options", "table", options)) end
    validateConfig(options)

    local tokens = M.tokenize(args, options)
    local values, positionals = {}, {}
    for _, token in ipairs(tokens) do
        if token.kind == "option" then
            if strict then checkToken(token, options, allowPositionals, allowNegative) end
            local name = token.name
            local value = token.value
            if value == nil then value = true end
            -- `--no-foo` is foo = false (in non-strict mode also for an unknown foo, as in Node).
            if allowNegative and startsWith(name, "no-") and options[name] == nil and token.value == nil then
                local positive = string.sub(name, 4)
                if typeOf(positive, options) == "boolean" or (not strict and options[positive] == nil) then
                    name, value = positive, false
                end
            end
            if options[name] ~= nil and options[name].multiple then
                local list = values[name]
                if list == nil then
                    list = {}
                    values[name] = list
                end
                list[#list + 1] = value
            else
                values[name] = value
            end
        elseif token.kind == "positional" then
            if not allowPositionals then
                errors.raise(parseError("ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL", "Unexpected argument '" .. token.value
                    .. "'. This command does not take positional arguments", 1))
            end
            positionals[#positionals + 1] = token.value
        end
    end
    for name, option in pairs(options) do
        if values[name] == nil and option.default ~= nil then
            local default = option.default
            if type(default) == "table" then
                local copy = {}
                for i, v in ipairs(default) do copy[i] = v end
                default = copy
            end
            values[name] = default
        end
    end
    local result = { values = values, positionals = positionals }
    if config.tokens then result.tokens = tokens end
    return result
end

return M
