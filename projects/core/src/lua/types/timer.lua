-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta timer

---Lua's timers, after luv's timers and hump.timer: a function run later or repeatedly, as a Timer handle.
---@class TimerModule
---@field async TimerAsyncModule The forms that wait in a task (`timer/async`).
local timer = {}

---A pending timer: a function run after a delay, every interval, or on the next turn of the loop.
---@class timer.Timer
local Timer = {}

---Stop it; nothing happens for a timer that already ran or was cancelled.
---@return timer.Timer self
function Timer:cancel() end

---Keep the process alive while it is pending (the default).
---@return timer.Timer self
function Timer:ref() end

---Let the process end while it is pending.
---@return timer.Timer self
function Timer:unref() end

---Whether it keeps the process alive.
---@return boolean
function Timer:hasRef() end

---Whether it is still pending (an `every` until it is cancelled).
---@return boolean
function Timer:isActive() end

---Start its countdown again, also after it ran or was cancelled (an immediate: nothing).
---@return timer.Timer self
function Timer:reset() end

---Call `fn(…)` once after `ms` milliseconds (at least one tick, 50 ms).
---@param ms number
---@param fn fun(...: any)
---@param ... any
---@return timer.Timer
function timer.after(ms, fn, ...) end

---Call `fn(…)` every `ms` milliseconds until it is cancelled.
---@param ms number
---@param fn fun(...: any)
---@param ... any
---@return timer.Timer
function timer.every(ms, fn, ...) end

---Call `fn(…)` on the next turn of the loop, before timers.
---@param fn fun(...: any)
---@param ... any
---@return timer.Timer
function timer.immediate(fn, ...) end

return timer
