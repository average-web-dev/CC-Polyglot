-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `config`: per-program configuration in /etc/<name>.json (#69; config.ts in Lua). A program defines its schema once
--- and reads and writes its values through the returned `Config`; the `config` program addresses a value as
--- `<name>.<key>`. Only values that were set are stored, the file is read on every access, and a change is announced
--- on the computer's event bus as `config_change`, which JavaScript's listeners hear as well. The checks are Java's
--- `internal/config` (values cross as JSON text); a key's own `validate` runs here. Lua tables have no order, so the
--- keys of a schema come sorted.

local native = require("internal/config")
local storage = require("storage")
local system = require("system")
local json = require("json")
local errors = require("internal/errors")
local validators = require("internal/validators")

local config = {}

config.ETC = "/etc"

local EVENT = "config_change"

local defined = {}

local function configError(code, message)
    return errors.new("ConfigError", code, message, 3)
end

--- A native failure as a ConfigError, when it is one.
local function checked(fn, ...)
    local results = table.pack(pcall(fn, ...))
    if results[1] then return table.unpack(results, 2, results.n) end
    local err = results[2]
    if type(err) == "table" and (err.code == "ERR_CONFIG_INVALID" or err.code == "ERR_CONFIG_UNKNOWN") then
        errors.raise(configError(err.code, err.message))
    end
    error(err, 0)
end

local function isPlainObject(value)
    return type(value) == "table" and getmetatable(value) == nil
end

local function encode(value)
    local ok, text = pcall(json.encode, value)
    if ok then return text end
    return nil
end

local function clone(value)
    if value == nil then return nil end
    return json.decode(json.encode(value))
end

local function sameValue(a, b)
    if a == nil or b == nil then return a == b end
    return encode(a) == encode(b)
end

local function typeName(value)
    if rawequal(value, json.null) then return "null" end
    if type(value) == "table" then return getmetatable(value) == json.array_mt and "array" or "object" end
    return type(value)
end

--- An empty table where an array is expected is an empty array (a Lua table cannot tell).
local function normalize(option, value)
    if option.type == "array" and type(value) == "table" and getmetatable(value) == nil and next(value) == nil then
        return setmetatable({}, json.array_mt)
    end
    return value
end

local function checkName(name)
    validators.validateString(name, "name")
    checked(native.checkName, name)
end

--- An option as JSON, its functions (`validate`) left out.
local function optionJson(option)
    local copy = {}
    for k, v in pairs(option) do
        if type(v) ~= "function" then copy[k] = v end
    end
    return encode(copy) or "null"
end

--- Why `value` does not fit `option`, or nil if it does: Java's checks, then the option's own `validate`.
local function problem(option, value)
    if value == nil then return "must not be undefined" end
    if option.type == "number" and type(value) == "number" and (value ~= value or value == math.huge or value == -math.huge) then
        return "expected a finite number"
    end
    local text = encode(value)
    if text == nil then return "expected a JSON value, got " .. typeName(value) end
    local err = native.problem(option.json, text)
    if err == nil and option.validate ~= nil then
        local custom = option.validate(value)
        if type(custom) == "string" then err = custom end
    end
    return err
end

--- A checked copy of the schema: the options the handle validates with (with their JSON), and nobody's table.
local function copySchema(name, schema)
    validators.validateTable(schema, "schema")
    local options = {}
    for key, option in pairs(schema) do
        local path = name .. "." .. tostring(key)
        if type(key) ~= "string" then errors.raise(configError("ERR_CONFIG_INVALID", path .. ": invalid key name")) end
        checked(native.checkKey, path, key)
        if type(option) ~= "table" then
            errors.raise(configError("ERR_CONFIG_INVALID", path .. ": unknown type undefined"))
        end
        local copy = {}
        for k, v in pairs(option) do copy[k] = v end
        copy.default = clone(normalize(copy, copy.default))
        if copy.enum ~= nil then copy.enum = clone(copy.enum) end
        copy.json = optionJson(copy)
        checked(native.checkOption, path, copy.json)
        local bad = problem(copy, copy.default)
        if bad ~= nil then errors.raise(configError("ERR_CONFIG_INVALID", path .. ": invalid default: " .. bad)) end
        options[key] = copy
    end
    return options
end

local function fileOf(name)
    return config.ETC .. "/" .. name .. ".json"
end

local function storeOf(name)
    return storage.open(fileOf(name), { indent = 2 })
end

local function invalidFile(name)
    return configError("ERR_CONFIG_INVALID", fileOf(name) .. ": invalid JSON")
end

--- The stored values of `name`. A missing file is empty; a file that is not a JSON object is empty too, unless
--- `strict` (before a write): then it is an error, so that a hand-broken file is not overwritten.
local function readStored(name, strict)
    local store = storeOf(name)
    local ok, value = pcall(store.get, store)
    if not ok then
        if type(value) ~= "table" or value.code ~= "ERR_STORAGE_INVALID" then error(value, 0) end
        if strict then errors.raise(invalidFile(name)) end
        return {}
    end
    if value == nil then return {} end
    if isPlainObject(value) then return value end
    if strict then errors.raise(invalidFile(name)) end
    return {}
end

--- Change the stored values of `name` under the file's lock; the file goes when nothing is left in it.
local function changeStored(name, change)
    local store = storeOf(name)
    local ok, err = pcall(store.update, store, function(value)
        if value ~= nil and not isPlainObject(value) then errors.raise(invalidFile(name)) end
        local stored = {}
        if value ~= nil then for k, v in pairs(value) do stored[k] = v end end
        change(stored)
        if next(stored) == nil then return nil end
        return stored
    end)
    if not ok then
        if type(err) == "table" and err.code == "ERR_STORAGE_INVALID" then errors.raise(invalidFile(name)) end
        error(err, 0)
    end
end

local function announce(name, key, oldValue, value)
    if sameValue(value, oldValue) then return end
    system.emit(EVENT, { name = name, key = key, path = name .. "." .. key, value = value, oldValue = oldValue })
end

-- ── listeners ───────────────────────────────────────────────────────────────────────────────────────────────────────

local wrappers = setmetatable({}, { __mode = "k" })
local MODULE_OWNER = {}

--- A change announced by a program that does not know the schema has no value for "not set": fill in the default.
local function withDefaults(change)
    local handle = defined[change.name]
    local option = handle and handle._options[change.key]
    if option == nil or (change.oldValue ~= nil and change.value ~= nil) then return change end
    local copy = {}
    for k, v in pairs(change) do copy[k] = v end
    if copy.oldValue == nil then copy.oldValue = clone(option.default) end
    if copy.value == nil then copy.value = clone(option.default) end
    return copy
end

local function checkEvent(event)
    if event ~= "change" then
        errors.raise(configError("ERR_CONFIG_UNKNOWN", "unknown event " .. json.encode(tostring(event))))
    end
end

local removeListener

local function addListener(owner, event, listener, filter, once)
    checkEvent(event)
    validators.validateFunction(listener, "listener")
    local wrapper
    wrapper = function(change)
        change = withDefaults(change)
        if not filter(change) then return end
        if once then removeListener(owner, event, listener, wrapper) end
        -- Emitted in another process, this runs as one of its listeners: the immediate makes it a task of our own.
        setImmediate(function() listener(change) end)
    end
    local byListener = wrappers[owner] or {}
    wrappers[owner] = byListener
    local list = byListener[listener] or {}
    list[#list + 1] = wrapper
    byListener[listener] = list
    system.on(EVENT, wrapper)
end

removeListener = function(owner, event, listener, only)
    checkEvent(event)
    validators.validateFunction(listener, "listener")
    local byListener = wrappers[owner]
    local list = byListener and byListener[listener]
    if list == nil or #list == 0 then return end
    local wrapper = only or list[#list]
    for i = #list, 1, -1 do
        if list[i] == wrapper then table.remove(list, i) break end
    end
    if #list == 0 then byListener[listener] = nil end
    system.off(EVENT, wrapper)
end

-- ── Config ──────────────────────────────────────────────────────────────────────────────────────────────────────────

local Config = {}
Config.__index = Config
config.Config = Config

local function sortedKeys(options)
    local keys = {}
    for key in pairs(options) do keys[#keys + 1] = key end
    table.sort(keys)
    return keys
end

--- A configuration's handle; `config.define` keeps one per name.
function Config.new(name, schema)
    checkName(name)
    local self = setmetatable({ name = name }, Config)
    self._options = copySchema(name, schema)
    self.schema = {}
    for key, option in pairs(self._options) do
        local copy = {}
        for k, v in pairs(option) do if k ~= "json" then copy[k] = v end end
        copy.default = clone(option.default)
        self.schema[key] = copy
    end
    return self
end

function Config:_option(key)
    validators.validateString(key, "key")
    local option = rawget(self._options, key)
    if option == nil then errors.raise(configError("ERR_CONFIG_UNKNOWN", self.name .. "." .. key .. ": unknown key")) end
    return option
end

--- The value of `key`: the stored one if it is still valid, else the default.
function Config:get(key)
    local option = self:_option(key)
    local stored = readStored(self.name, false)[key]
    if stored ~= nil and problem(option, stored) == nil then return clone(stored) end
    return clone(option.default)
end

--- Whether `key` has a stored (valid) value of its own.
function Config:has(key)
    local option = self:_option(key)
    local stored = readStored(self.name, false)[key]
    return stored ~= nil and problem(option, stored) == nil
end

--- Store `value` for `key` after validating it; announces a change if the effective value changed.
function Config:set(key, value)
    local option = self:_option(key)
    value = normalize(option, value)
    local bad = problem(option, value)
    if bad ~= nil then errors.raise(configError("ERR_CONFIG_INVALID", self.name .. "." .. key .. ": " .. bad)) end
    local oldValue
    changeStored(self.name, function(stored)
        oldValue = self:get(key)
        stored[key] = clone(value)
    end)
    announce(self.name, key, oldValue, self:get(key))
end

--- Forget the stored value of `key`, so the default applies again.
function Config:unset(key)
    self:_option(key)
    if readStored(self.name, true)[key] == nil then return end
    local oldValue
    changeStored(self.name, function(stored)
        oldValue = self:get(key)
        stored[key] = nil
    end)
    announce(self.name, key, oldValue, self:get(key))
end

--- The keys of the schema, sorted.
function Config:keys()
    return sortedKeys(self._options)
end

--- Every key with its effective value.
function Config:all()
    local out = {}
    for _, key in ipairs(self:keys()) do out[key] = self:get(key) end
    return out
end

function Config:on(event, listener)
    addListener(self, event, listener, function(change) return change.name == self.name end, false)
    return self
end

function Config:once(event, listener)
    addListener(self, event, listener, function(change) return change.name == self.name end, true)
    return self
end

function Config:off(event, listener)
    removeListener(self, event, listener)
    return self
end

--- What a schema says, with its functions as their kind: the same definition gives the same fingerprint.
local function fingerprint(options)
    local parts = {}
    for _, key in ipairs(sortedKeys(options)) do
        local option = options[key]
        parts[#parts + 1] = key .. "=" .. option.json .. (option.validate ~= nil and "+validate" or "")
    end
    return table.concat(parts, ";")
end

--- Define the configuration `name` and get its handle. Defining the same schema again returns the existing handle;
--- a different schema for a defined name is an error. Stored values stay.
function config.define(name, schema)
    local handle = Config.new(name, schema)
    local existing = defined[name]
    if existing ~= nil then
        if fingerprint(existing._options) ~= fingerprint(handle._options) then
            errors.raise(configError("ERR_CONFIG_INVALID", name .. ": already defined with a different schema"))
        end
        return existing
    end
    defined[name] = handle
    return handle
end

--- The handle of a defined configuration, or nil.
function config.getConfig(name)
    return defined[name]
end

--- The names of the defined configurations, sorted.
function config.names()
    return sortedKeys(defined)
end

local function split(path)
    validators.validateString(path, "path")
    local dot = string.find(path, ".", 1, true)
    local handle = dot and defined[string.sub(path, 1, dot - 1)]
    if handle == nil then errors.raise(configError("ERR_CONFIG_UNKNOWN", path .. ": unknown key")) end
    return handle, string.sub(path, dot + 1)
end

--- The value of `<name>.<key>`.
function config.get(path)
    local handle, key = split(path)
    return handle:get(key)
end

--- Set `<name>.<key>` (validated, persisted).
function config.set(path, value)
    local handle, key = split(path)
    handle:set(key, value)
end

--- Reset `<name>.<key>` to its default.
function config.unset(path)
    local handle, key = split(path)
    handle:unset(key)
end

--- The option of `<name>.<key>`.
function config.option(path)
    local handle, key = split(path)
    local option = rawget(handle.schema, key)
    if option == nil then errors.raise(configError("ERR_CONFIG_UNKNOWN", path .. ": unknown key")) end
    return option
end

--- Every defined key whose path starts with `prefix`, with its value, default and whether it was set.
function config.list(prefix)
    if prefix == nil then prefix = "" end
    validators.validateString(prefix, "prefix")
    local out = {}
    for _, name in ipairs(config.names()) do
        local handle = defined[name]
        for _, key in ipairs(handle:keys()) do
            local path = name .. "." .. key
            if string.sub(path, 1, #prefix) == prefix then
                local option = handle._options[key]
                out[#out + 1] = {
                    path = path, name = name, key = key, type = option.type, value = handle:get(key),
                    default = clone(option.default), isSet = handle:has(key), description = option.description or "",
                }
            end
        end
    end
    return out
end

--- Read `text` as a value of `<name>.<key>`'s type, as the `config` program does with its argument.
function config.parse(path, text)
    local option = config.option(path)
    validators.validateString(text, "text")
    return json.decode(checked(native.parse, path, option.type, text))
end

-- ── values without a schema ─────────────────────────────────────────────────────────────────────────────────────────

local function splitRaw(path)
    validators.validateString(path, "path")
    local dot = string.find(path, ".", 1, true)
    if dot == nil then errors.raise(configError("ERR_CONFIG_INVALID", path .. ": expected <name>.<key>")) end
    local name, key = string.sub(path, 1, dot - 1), string.sub(path, dot + 1)
    checkName(name)
    checked(native.checkKey, path, key)
    return name, key
end

--- The stored value of `<name>.<key>` as it is on disk, whether or not the name is defined (nil: none).
function config.rawGet(path)
    local name, key = splitRaw(path)
    return clone(readStored(name, false)[key])
end

--- The keys stored for the configuration `name` as on disk, defined or not (sorted).
function config.rawKeys(name)
    checkName(name)
    return sortedKeys(readStored(name, false))
end

--- Store a JSON `value` for `<name>.<key>` without a schema: checked once the program defines the key.
function config.rawSet(path, value)
    local name, key = splitRaw(path)
    if value == nil then errors.raise(configError("ERR_CONFIG_INVALID", path .. ": must not be undefined")) end
    local oldValue
    changeStored(name, function(stored)
        oldValue = stored[key]
        stored[key] = clone(value)
    end)
    announce(name, key, oldValue, value)
end

--- Remove the stored value of `<name>.<key>` without a schema.
function config.rawUnset(path)
    local name, key = splitRaw(path)
    if readStored(name, true)[key] == nil then return end
    local oldValue
    changeStored(name, function(stored)
        oldValue = stored[key]
        stored[key] = nil
    end)
    announce(name, key, oldValue, nil)
end

--- Listen to changes of every configuration (the listener belongs to the calling process).
function config.on(event, listener)
    addListener(MODULE_OWNER, event, listener, function() return true end, false)
    return config
end

function config.once(event, listener)
    addListener(MODULE_OWNER, event, listener, function() return true end, true)
    return config
end

function config.off(event, listener)
    removeListener(MODULE_OWNER, event, listener)
    return config
end

return config
