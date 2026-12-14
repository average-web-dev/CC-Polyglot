-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta service/async

---`service` in a task (JS's `service/promises`): `start`, `stop`, `restart` and `reload` wait for the service manager
---in the calling task, so the process's other tasks run meanwhile. The rest is `service`'s.
---@class ServiceAsyncModule
local service = {}

---@param unit ServiceUnit|{ name: string } The unit, with its `name` (the file's).
---@return string
function service.register(unit) end

---@param name string
function service.unregister(name) end

---@return ServiceStatus[]
function service.list() end

---@param name string
---@return ServiceStatus
function service.status(name) end

---Start a unit; the task waits until it runs.
---@param name string
function service.start(name) end

---Stop a unit; the task waits until it ended.
---@param name string
function service.stop(name) end

---@param name string
function service.restart(name) end

---@param name string
function service.reload(name) end

---@param name string
function service.enable(name) end

---@param name string
function service.disable(name) end

---@param name string
---@param lines? integer
---@return string[]
function service.logs(name, lines) end

function service.ready() end

---@return string|nil
function service.current() end

return service
