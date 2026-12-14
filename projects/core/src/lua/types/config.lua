-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta config

---Per-program configuration: a program defines the keys it understands once (type, default, validation) and its
---values are stored in `/etc/<name>.json`, the same files as JavaScript's. The `config` program lists, reads and sets
---them as `<name>.<key>`. Lua tables have no order, so keys come sorted.
---@class ConfigModule
---@field ETC string The directory the files live in (`/etc`).
---@field Config config.Config The handles' class: `config.Config.new(name, schema)`.
local config = {}

---One configuration key.
---@class ConfigOption
---@field type "string"|"number"|"boolean"|"array"|"object"|"any" The JSON type of the value ("any" leaves checking to `enum` / `validate`).
---@field default any Used while the key has no valid stored value; must itself be valid. An empty table is an empty array for type "array".
---@field description? string What the key does (shown by `config list`).
---@field integer? boolean "number": the value must be an integer.
---@field min? number "number": the smallest allowed value.
---@field max? number "number": the largest allowed value.
---@field enum? any[] The only allowed values (compared as JSON).
---@field items? "string"|"number"|"boolean" "array": the type every item must have.
---@field values? "string"|"number"|"boolean" "object": the type every property value must have.
local ConfigOption = {}

---A further check (optional): return a message to reject the value, nil to accept it.
---@param value any
---@return string|nil
function ConfigOption.validate(value) end

---What `config_change` and `on("change")` listeners get.
---@class ConfigChange
---@field name string The configuration, e.g. "gps".
---@field key string The key within it, e.g. "timeout".
---@field path string `<name>.<key>`.
---@field value any The effective value now (the default after an `unset`).
---@field oldValue any The effective value before.

---A key as `list` reports it.
---@class ConfigEntry
---@field path string
---@field name string
---@field key string
---@field type "string"|"number"|"boolean"|"array"|"object"|"any"
---@field value any The effective value.
---@field default any
---@field isSet boolean Whether a value is stored (otherwise the default applies).
---@field description string

---Raised for unknown keys (`ERR_CONFIG_UNKNOWN`) and values that are not valid (`ERR_CONFIG_INVALID`).
---@class ConfigError
---@field name string "ConfigError".
---@field code "ERR_CONFIG_UNKNOWN"|"ERR_CONFIG_INVALID"
---@field message string
---@field traceback string Where it was raised.

---The handle of one defined configuration; methods take a colon.
---@class config.Config
---@field name string
---@field schema table<string, ConfigOption> A copy of the schema: changing it does not change the checks.
local Config = {}

---A handle without registering it (`config.define` keeps one per name).
---@param name string
---@param schema table<string, ConfigOption>
---@return config.Config
function Config.new(name, schema) end

---The stored value if it is still valid, else the default. Tables are copies.
---@param key string
---@return any
function Config:get(key) end

---Whether `key` has a stored value of its own.
---@param key string
---@return boolean
function Config:has(key) end

---Validate and store `value`; a change is announced when the effective value differs. Raises if `/etc/<name>.json`
---exists but is not a JSON object (it is not overwritten).
---@param key string
---@param value any
function Config:set(key, value) end

---Drop the stored value, so the default applies again.
---@param key string
function Config:unset(key) end

---The keys of the schema, sorted.
---@return string[]
function Config:keys() end

---Every key with its effective value.
---@return table<string, any>
function Config:all() end

---Listen to changes of this configuration, made by any program on the computer (in any language). The listener is
---called on a later turn of the calling process.
---@param event "change"
---@param listener fun(change: ConfigChange)
---@return config.Config
function Config:on(event, listener) end

---@param event "change"
---@param listener fun(change: ConfigChange)
---@return config.Config
function Config:once(event, listener) end

---@param event "change"
---@param listener fun(change: ConfigChange)
---@return config.Config
function Config:off(event, listener) end

---Define the configuration `name` (a file `/etc/<name>.json`); raises if a default is invalid. Defining the same
---schema again returns the same handle, a different schema for a defined name is an error.
---@param name string
---@param schema table<string, ConfigOption>
---@return config.Config
function config.define(name, schema) end

---The handle of a defined configuration.
---@param name string
---@return config.Config|nil
function config.getConfig(name) end

---The defined configurations, sorted.
---@return string[]
function config.names() end

---The value of `<name>.<key>`.
---@param path string
---@return any
function config.get(path) end

---Set `<name>.<key>`.
---@param path string
---@param value any
function config.set(path, value) end

---Reset `<name>.<key>` to its default.
---@param path string
function config.unset(path) end

---The option of `<name>.<key>`.
---@param path string
---@return ConfigOption
function config.option(path) end

---Every defined key whose path starts with `prefix`.
---@param prefix? string
---@return ConfigEntry[]
function config.list(prefix) end

---Read text as a value of the key's type (strings as is, numbers, booleans, otherwise JSON).
---@param path string
---@param text string
---@return any
function config.parse(path, text) end

---The stored value of `<name>.<key>` as on disk, defined or not (nil: none).
---@param path string
---@return any
function config.rawGet(path) end

---The keys stored for the configuration `name` as on disk, defined or not (sorted).
---@param name string
---@return string[]
function config.rawKeys(name) end

---Store a JSON value without a schema (checked when the program defines the key).
---@param path string
---@param value any
function config.rawSet(path, value) end

---Remove a stored value without a schema.
---@param path string
function config.rawUnset(path) end

---Listen to changes of every configuration.
---@param event "change"
---@param listener fun(change: ConfigChange)
---@return ConfigModule
function config.on(event, listener) end

---@param event "change"
---@param listener fun(change: ConfigChange)
---@return ConfigModule
function config.once(event, listener) end

---@param event "change"
---@param listener fun(change: ConfigChange)
---@return ConfigModule
function config.off(event, listener) end

return config
