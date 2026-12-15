-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `service`: programs as systemd-like services (#68; service.ts in Lua). The service manager runs in the OS's root
--- process (JavaScript); this module is its client: units are JSON files in /etc/services, and the calls that need
--- the manager are kernel messages to pid 0 (`{ service = { id, op, name } }`, answered with
--- `{ serviceReply = id, ok, value | error }`), the same protocol as JS's. `start`, `stop`, `restart`, `reload`,
--- `status` and `list` wait for the answer; `service/async` has the first four for tasks.

local fs = require("fs")
local json = require("json")
local kernel = require("internal/kernel")
local client = require("internal/service_client")
local errors = require("internal/errors")
local validators = require("internal/validators")
local timers = require("internal/timer")

local service = {}

local ETC_UNITS = "/etc/services"
local LOG_DIR = "/var/log"

-- ── Units ───────────────────────────────────────────────────────────────────────────────────────────────────────────

local DEVICE_KINDS = { "standard", "turtle", "pocket", "command" }
local RESTART_POLICIES = { no = true, ["on-failure"] = true, always = true }
local TYPES = { simple = true, notify = true }

local function unitError(name, message)
    errors.raise(errors.new("Error", nil, "unit " .. name .. ": " .. message, 4))
end

local function isList(value)
    if type(value) ~= "table" then return false end
    local n = 0
    for _ in pairs(value) do n = n + 1 end
    return n == #value
end

local function stringArray(name, field, value)
    if not isList(value) then unitError(name, field .. " must be an array of strings") end
    for _, item in ipairs(value) do
        if type(item) ~= "string" then unitError(name, field .. " must be an array of strings") end
    end
    return value
end

--- Check a unit's fields as the manager does (internal/services.ts `normalize`), before it is written.
local function checkUnit(name, unit)
    if not string.match(name, "^[A-Za-z0-9_.@-]+$") then
        unitError(name, "invalid name (letters, digits, _ . @ - only)")
    end
    local exec = unit.exec
    if type(exec) == "string" then
        exec = {}
        for word in string.gmatch(unit.exec, "%S+") do exec[#exec + 1] = word end
    else
        exec = stringArray(name, "exec", exec or {})
    end
    if #exec == 0 then unitError(name, "exec must name a program") end
    local function optional(field, check, what)
        local value = unit[field]
        if value ~= nil and not check(value) then unitError(name, field .. " must be " .. what) end
    end
    local function number(min)
        return function(v) return type(v) == "number" and v == v and v ~= math.huge and v >= min end
    end
    optional("env", function(v)
        if type(v) ~= "table" or getmetatable(v) == json.array_mt or (#v > 0) then return false end
        for _, s in pairs(v) do if type(s) ~= "string" then return false end end
        return true
    end, "an object of strings")
    optional("description", function(v) return type(v) == "string" end, "a string")
    optional("cwd", function(v) return type(v) == "string" and string.sub(v, 1, 1) == "/" end, "an absolute path")
    optional("restart", function(v) return RESTART_POLICIES[v] == true end, "'no', 'on-failure' or 'always'")
    optional("restartDelay", number(0), "a number ≥ 0")
    optional("restartLimit", function(v) return type(v) == "number" and v == math.floor(v) and v >= 0 end, "an integer ≥ 0")
    if unit.after ~= nil then stringArray(name, "after", unit.after) end
    if unit.requires ~= nil then stringArray(name, "requires", unit.requires) end
    if unit.devices ~= nil then
        for _, kind in ipairs(stringArray(name, "devices", unit.devices)) do
            local known = false
            for _, k in ipairs(DEVICE_KINDS) do known = known or k == kind end
            if not known then
                unitError(name, "devices: unknown kind " .. kind .. " (" .. table.concat(DEVICE_KINDS, ", ") .. ")")
            end
        end
    end
    optional("type", function(v) return TYPES[v] == true end, "'simple' or 'notify'")
    optional("enabled", function(v) return type(v) == "boolean" end, "a boolean")
    optional("startTimeout", number(0), "a number ≥ 0")
    optional("stopTimeout", number(0), "a number ≥ 0")
end

local function etcPath(name)
    return ETC_UNITS .. "/" .. name .. ".json"
end

local function writeUnit(name, value)
    fs.mkdirSync(ETC_UNITS, { recursive = true })
    fs.writeFileSync(etcPath(name), json.encode(value, { indent = 2 }) .. "\n")
end

local function readEtc(name)
    if not fs.existsSync(etcPath(name)) then return {} end
    return json.decode(fs.readFileSync(etcPath(name), "utf8"))
end

--- Write a unit to /etc/services/<name>.json (enabled unless it says otherwise); returns its name.
function service.register(unit)
    validators.validateTable(unit, "unit")
    validators.validateString(unit.name, "unit.name")
    local name = unit.name
    local value = { enabled = true }
    for k, v in pairs(unit) do
        if k ~= "name" then value[k] = v end
    end
    checkUnit(name, value)
    writeUnit(name, value)
    return name
end

--- Stop a unit and delete its /etc file (an override of a ROM unit goes, the ROM unit stays).
function service.unregister(name)
    validators.validateString(name, "name")
    if not fs.existsSync(etcPath(name)) then
        -- status raises "Unit <name> not found" (ENOENT) when there is none at all.
        client.invoke("status", name)
        errors.raise(errors.new("Error", nil, name .. " is a system unit and cannot be unregistered", 2))
    end
    client.invoke("stop", name)
    fs.rmSync(etcPath(name))
end

local function setEnabled(name, enabled)
    validators.validateString(name, "name")
    client.invoke("status", name)
    local value = readEtc(name)
    value.enabled = enabled
    writeUnit(name, value)
end

--- Start the unit at boot (writes `enabled` into its /etc file).
function service.enable(name) setEnabled(name, true) end

--- Do not start the unit at boot.
function service.disable(name) setEnabled(name, false) end

--- Every unit (system and own) with its state.
function service.list()
    return client.invoke("list")
end

--- One unit's state; raises ENOENT if there is none.
function service.status(name)
    validators.validateString(name, "name")
    return client.invoke("status", name)
end

--- Start a unit (and the units it requires) now; returns once it runs (a 'notify' unit: once it is ready).
function service.start(name)
    validators.validateString(name, "name")
    client.invoke("start", name)
end

--- Stop a unit: SIGTERM to its process group, SIGKILL after its stop timeout; returns once it ended.
function service.stop(name)
    validators.validateString(name, "name")
    client.invoke("stop", name)
end

function service.restart(name)
    validators.validateString(name, "name")
    client.invoke("restart", name)
end

--- Send a running unit SIGHUP (its 'reload' listeners); raises if it has none.
function service.reload(name)
    validators.validateString(name, "name")
    client.invoke("reload", name)
end

--- The last `lines` lines of the unit's log (/var/log/<name>.log), all without `lines`.
function service.logs(name, lines)
    validators.validateString(name, "name")
    if lines ~= nil then validators.validateInteger(lines, "lines", 0) end
    local text = ""
    for _, path in ipairs({ LOG_DIR .. "/" .. name .. ".log.1", LOG_DIR .. "/" .. name .. ".log" }) do
        if fs.existsSync(path) then text = text .. fs.readFileSync(path, "utf8") end
    end
    local all = {}
    if text ~= "" then
        text = string.gsub(text, "\n$", "")
        for line in string.gmatch(text .. "\n", "(.-)\n") do all[#all + 1] = line end
    end
    if lines == nil then return all end
    local out = {}
    for i = math.max(1, #all - lines + 1), #all do out[#out + 1] = all[i] end
    return out
end

--- The name of the service the calling program runs as, or nil.
function service.current()
    local info = kernel.info(kernel.pid())
    return info and info.service
end

--- In a service of type 'notify': it is up now. Does not block.
function service.ready()
    local name = service.current()
    if name == nil or kernel.pid() == 0 then return end
    kernel.send(0, { service = { op = "ready", name = name } })
end

-- ── Lifecycle listeners ─────────────────────────────────────────────────────────────────────────────────────────────

local EVENTS = { "start", "stop", "reload" }
local stopListeners = {}

--- SIGTERM of a program with 'stop' listeners: run them one after another (in the signal's task, so they may wait),
--- then end.
local function onTerminate()
    for _, listener in ipairs({ table.unpack(stopListeners) }) do
        local ok, err = pcall(listener)
        if not ok then
            process.exitCode = 1
            process.stderr:write("<service stop>: " .. tostring(err) .. "\n")
            break
        end
    end
    process.exit()
end

--- Listen to the service's lifecycle: "start" (soon, if the program runs as a service), "stop" (SIGTERM: the
--- listeners run, then the program ends) and "reload" (SIGHUP).
function service.on(event, listener)
    validators.validateOneOf(event, "event", EVENTS)
    validators.validateFunction(listener, "listener")
    if event == "reload" then
        process.on("SIGHUP", listener)
    elseif event == "stop" then
        if #stopListeners == 0 then process.on("SIGTERM", onTerminate) end
        stopListeners[#stopListeners + 1] = listener
    elseif service.current() ~= nil then
        timers.immediate(listener)
    end
    return service
end

function service.off(event, listener)
    validators.validateOneOf(event, "event", EVENTS)
    if event == "reload" then
        process.off("SIGHUP", listener)
    elseif event == "stop" then
        for i = #stopListeners, 1, -1 do
            if stopListeners[i] == listener then
                table.remove(stopListeners, i)
                break
            end
        end
        if #stopListeners == 0 then process.off("SIGTERM", onTerminate) end
    end
    return service
end

return service
