-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `peripheral`: the devices of the computer (peripheral.ts in Lua), named by id, side, UUID or `/dev` path. A wrapped
--- device's methods are called with a colon (`modem:open(1)`), and its positions (inventory slots) count from 1.
--- `peripheral/async` has the forms that wait in a task.

local native = require("internal/peripheral")
local bus = require("internal/events")
local validators = require("internal/validators")

local peripheral = {}

local EVENTS = { attach = "device_attach", detach = "device_detach" }
local EVENT_NAMES = { "attach", "detach" }

--- The id of the device `idOrPath` names, or `idOrPath` itself when it names none (the natives then answer for it).
local function idOf(idOrPath)
    validators.validateString(idOrPath, "idOrPath")
    return native.resolve(idOrPath) or idOrPath
end

--- What `id` is, or nil if no such device is attached.
local function infoOf(id)
    local types = native.getType(id)
    if types == nil then return nil end
    return { id = id, uuid = native.getUuid(id) or "", types = types, path = native.getPath(id) }
end

peripheral.getNames = native.getNames
peripheral.getDeviceOn = native.getDeviceOn

function peripheral.getUuid(idOrPath) return native.getUuid(idOf(idOrPath)) end
function peripheral.isPresent(idOrPath) return native.isPresent(idOf(idOrPath)) end
function peripheral.getType(idOrPath) return native.getType(idOf(idOrPath)) end
function peripheral.hasType(idOrPath, type) return native.hasType(idOf(idOrPath), type) end
function peripheral.getMethods(idOrPath) return native.getMethods(idOf(idOrPath)) end
function peripheral.call(idOrPath, method, ...) return native.call(idOf(idOrPath), method, ...) end

--- Every attached device, as `{ id, uuid, types, path? }`, in id order.
function peripheral.list()
    local devices = {}
    for _, id in ipairs(native.getNames()) do
        local info = infoOf(id)
        if info ~= nil then devices[#devices + 1] = info end
    end
    return devices
end

function peripheral.get(idOrPath)
    validators.validateString(idOrPath, "idOrPath")
    local id = native.resolve(idOrPath)
    return id and infoOf(id)
end

--- The device's methods as a table (`device:method(…)`), with `id`, `uuid`, `type` (its first) and `types`; nil if
--- no such device is attached.
function peripheral.wrap(idOrPath)
    validators.validateString(idOrPath, "idOrPath")
    local id = native.resolve(idOrPath)
    if id == nil then return nil end
    local types, methods, uuid = native.getType(id), native.getMethods(id), native.getUuid(id)
    if types == nil or methods == nil or uuid == nil then return nil end

    local device = { id = id, uuid = uuid, type = types[1], types = types }
    for _, method in ipairs(methods) do
        device[method] = function(_, ...) return native.call(id, method, ...) end
    end
    return device
end

--- Every device of `type`, wrapped, that `filter(device)` (if given) accepts.
function peripheral.find(type, filter)
    validators.validateString(type, "type")
    if filter ~= nil then validators.validateFunction(filter, "filter") end
    local found = {}
    for _, id in ipairs(native.getNames()) do
        if native.hasType(id, type) then
            local device = peripheral.wrap(id)
            if device ~= nil and (filter == nil or filter(device)) then found[#found + 1] = device end
        end
    end
    return found
end

--- Listen for devices: "attach" / "detach" with the device's `{ id, uuid, types, path }`.
function peripheral.on(event, listener)
    validators.validateOneOf(event, "event", EVENT_NAMES)
    bus.on(EVENTS[event], listener)
    return peripheral
end

function peripheral.once(event, listener)
    validators.validateOneOf(event, "event", EVENT_NAMES)
    bus.once(EVENTS[event], listener)
    return peripheral
end

function peripheral.off(event, listener)
    validators.validateOneOf(event, "event", EVENT_NAMES)
    bus.off(EVENTS[event], listener)
    return peripheral
end

return peripheral
