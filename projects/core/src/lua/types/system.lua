-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta system

---The computer: the functions of the native `internal/system`, its processes and the event bus.
---@class SystemModule : SystemAPI
---@field Signal table<string, integer> The signals by name, with their numbers on Linux (`Signal.SIGKILL` is 9).
local system = {}

---A process of the computer, as `processes` and `process` report it.
---@class ProcessInfo
---@field pid integer
---@field ppid integer The parent's pid (0 for the root).
---@field pgid integer The process group.
---@field sid integer The session.
---@field argv string[] The program and its arguments.
---@field cwd string
---@field tty integer|nil The controlling TTY.
---@field state "running"|"stopped"
---@field service string The service it belongs to ("" if none).
---@field startTime number When it started (`system.clock()`).

---The world's day and time of day as a date table in UTC (`os.date("!*t")`): day 1 (`system.day()`) is 1970-01-01,
---its time of day (`system.time()`) the UTC time.
---@return osdate
function system.gameDate() end

---The processes of the computer.
---@return ProcessInfo[]
function system.processes() end

---One process, or nil.
---@param pid integer
---@return ProcessInfo|nil
function system.process(pid) end

---Listen to an event of the bus (`processStart` / `processEnd` are `process_start` / `process_end`). Each call runs
---as a task.
---@param event string
---@param listener fun(...: any)
---@return SystemModule
function system.on(event, listener) end

---Listen to the next event of that name only.
---@param event string
---@param listener fun(...: any)
---@return SystemModule
function system.once(event, listener) end

---Stop listening.
---@param event string
---@param listener fun(...: any)
---@return SystemModule
function system.off(event, listener) end

---The number of listeners of an event.
---@param event string
---@return integer
function system.listenerCount(event) end

---Emit an event to every process listening (not a native event).
---@param event string
---@param ... any
---@return boolean
function system.emit(event, ...) end

return system
