---@meta internal/peripheral

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---The devices (peripherals) of a computer, by id: those on its sides, those that are part of it on no side (a turtle's modules) and those reached through a network (a wired modem's remote peripherals, attached with IComputerAccess.attachDevice) alike.
---@class PeripheralAPI
local peripheral = {}

---The ids of every attached device, on a side, on none (part of the computer) or reached through a network, sorted.
---@return string[]
function peripheral.getNames() end

---The id of the device on a side.
---@param sideName string
---@return string|nil
function peripheral.getDeviceOn(sideName) end

---The UUID of a device: kept with the device next to its id, like a Linux file system's UUID.
---@param name string
---@return string|nil
function peripheral.getUuid(name) end

---Name an attached device in /dev: its file /dev/<name> and /dev/by-uuid/<uuid>, both { id, uuid, types } as JSON.
---@param id string
---@param name string
---@return boolean
function peripheral.nameDevice(id, name) end

---Remove a device's files from /dev (it was detached).
---@param id string
---@return string|nil
function peripheral.unnameDevice(id) end

---The id of the attached device something names: its id, a side, its UUID, or its path in /dev (/dev/monitor0, /dev/by-uuid/<uuid>).
---@param idOrPath string
---@return string|nil
function peripheral.resolve(idOrPath) end

---A device's path in /dev, once the OS named it.
---@param id string
---@return string|nil
function peripheral.getPath(id) end

---Whether a device is attached.
---@param name string
---@return boolean
function peripheral.isPresent(name) end

---The types of a device: its primary type first, then any additional types.
---@param name string
---@return string[]|nil
function peripheral.getType(name) end

---Whether a device has a type (primary or additional).
---@param name string
---@param type string
---@return boolean|nil
function peripheral.hasType(name, type) end

---The names of the methods a device provides.
---@param name string
---@return string[]|nil
function peripheral.getMethods(name) end

---Call a method of a device.
---@param name string
---@param method string
---@param ... any
---@return any
function peripheral.call(name, method, ...) end

return peripheral
