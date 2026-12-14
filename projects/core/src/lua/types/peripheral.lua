-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta peripheral

---The computer's devices. A device has an id (`monitor_3`), the same on every computer and wherever it is attached, and
---a UUID kept with it. Functions that take a device accept its id, its UUID, its /dev path (`/dev/monitor0`,
---`/dev/by-uuid/<uuid>`) or the side it is on. A wrapped device's methods take a colon (`modem:open(1)`); its
---positions (inventory slots) count from 1.
---@class PeripheralModule
local peripheral = {}

---A device, as list() / get() report it (a snapshot).
---@class DeviceInfo
---@field id string Its id: `<type>_<n>`, the same on every computer.
---@field uuid string Its UUID, kept with the device next to its id.
---@field types string[] Its types: the primary type first.
---@field path? string Its device file (`/dev/monitor0`), once the OS named it.

---A device's methods, as `peripheral.wrap` gives them (each device type's class extends it).
---@class IPeripheral

---The ids of every attached device, sorted.
---@return string[]
function peripheral.getNames() end

---The id of the device on a side, or nil.
---@param sideName string
---@return string|nil
function peripheral.getDeviceOn(sideName) end

---A device's UUID, or nil if it is not attached.
---@param idOrPath string
---@return string|nil
function peripheral.getUuid(idOrPath) end

---Whether a device is attached.
---@param idOrPath string
---@return boolean
function peripheral.isPresent(idOrPath) end

---A device's types (the primary one first), or nil if it is not attached.
---@param idOrPath string
---@return string[]|nil
function peripheral.getType(idOrPath) end

---Whether a device has a type; nil if it is not attached.
---@param idOrPath string
---@param type string
---@return boolean|nil
function peripheral.hasType(idOrPath, type) end

---A device's method names, or nil if it is not attached.
---@param idOrPath string
---@return string[]|nil
function peripheral.getMethods(idOrPath) end

---Call a device's method; returns what it returns.
---@param idOrPath string
---@param method string
---@param ... any
---@return any ...
function peripheral.call(idOrPath, method, ...) end

---Every attached device, sorted by id.
---@return DeviceInfo[]
function peripheral.list() end

---A device, or nil if it is not attached.
---@param idOrPath string
---@return DeviceInfo|nil
function peripheral.get(idOrPath) end

---A device's methods as a table (`peripheral.wrap('monitor_0'):setTextScale(2)`), with the fields `id`, `uuid`,
---`type` (its primary type) and `types`; nil if it is not attached.
---@param idOrPath string
---@return IPeripheral|nil
function peripheral.wrap(idOrPath) end

---Every device of a type, wrapped, that `filter` (if given) accepts.
---@param type string
---@param filter? fun(device: IPeripheral): boolean
---@return IPeripheral[]
function peripheral.find(type, filter) end

---Listen for devices: "attach" / "detach" with the device (its `path` set).
---@param event "attach"|"detach"
---@param listener fun(device: DeviceInfo)
---@return PeripheralModule
function peripheral.on(event, listener) end

---Listen for the next "attach" / "detach" only.
---@param event "attach"|"detach"
---@param listener fun(device: DeviceInfo)
---@return PeripheralModule
function peripheral.once(event, listener) end

---Remove a listener.
---@param event "attach"|"detach"
---@param listener fun(device: DeviceInfo)
---@return PeripheralModule
function peripheral.off(event, listener) end

return peripheral
