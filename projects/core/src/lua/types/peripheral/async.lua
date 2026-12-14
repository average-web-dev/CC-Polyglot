-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta peripheral/async

---`peripheral` in a task (JS's `peripheral/promises`): a call waits in the task, so the process's other tasks go on
---while a device's method runs on the server's main thread.
---@class PeripheralAsyncModule
local peripheral = {}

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

---A device's types, or nil if it is not attached.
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

---Call a device's method in the task; returns what it returns, or raises its error.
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

return peripheral
