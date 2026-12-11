-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta timers

---Node's timers: the timer globals as a module, and `async`, the forms that wait in a task.
---@class TimersModule
---@field async TimersAsyncModule The forms that wait in a task (`timers/async`).
local timers = {}

---A timeout or interval.
---@class Timeout
local Timeout = {}

---Keep the process alive while it is pending (the default).
---@return Timeout self
function Timeout:ref() end

---Let the process end while it is pending.
---@return Timeout self
function Timeout:unref() end

---Whether it keeps the process alive.
---@return boolean
function Timeout:hasRef() end

---Start its countdown again.
---@return Timeout self
function Timeout:refresh() end

---Clear it.
---@return Timeout self
function Timeout:close() end

---An immediate.
---@class Immediate
local Immediate = {}

---@return Immediate self
function Immediate:ref() end

---@return Immediate self
function Immediate:unref() end

---@return boolean
function Immediate:hasRef() end

---Call `callback(…)` after `delay` ms (at least one tick, 50 ms).
---@param callback fun(...: any)
---@param delay? number
---@param ... any
---@return Timeout
function timers.setTimeout(callback, delay, ...) end

---Clear a timeout (or its id).
---@param timeout Timeout|integer|nil
function timers.clearTimeout(timeout) end

---Call `callback(…)` every `delay` ms.
---@param callback fun(...: any)
---@param delay? number
---@param ... any
---@return Timeout
function timers.setInterval(callback, delay, ...) end

---Clear an interval (or its id).
---@param interval Timeout|integer|nil
function timers.clearInterval(interval) end

---Call `callback(…)` on the next turn of the loop, before timers.
---@param callback fun(...: any)
---@param ... any
---@return Immediate
function timers.setImmediate(callback, ...) end

---Clear an immediate.
---@param immediate Immediate|nil
function timers.clearImmediate(immediate) end

return timers
