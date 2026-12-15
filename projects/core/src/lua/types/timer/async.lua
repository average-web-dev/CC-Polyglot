-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta timer/async

---Timers that wait in a task (JS's `timers/promises`).
---@class TimerAsyncModule
local timer = {}

---@class TimerOptions
---@field ref? boolean false: the process may end while it waits.

---An iterator over the ticks of an interval (`every`): each step waits for the next tick; its count from 1 and the
---value; nil once closed.
---@class IntervalIterator
---@overload fun(): integer|nil, any
local IntervalIterator = {}

---Stop the interval, end the loop.
function IntervalIterator:close() end

---Wait `ms` milliseconds; `value`.
---@generic T
---@param ms number
---@param value? T
---@param options? TimerOptions
---@return T
function timer.after(ms, value, options) end

---Wait for the next turn of the loop; `value`.
---@generic T
---@param value? T
---@param options? TimerOptions
---@return T
function timer.immediate(value, options) end

---An iterator that waits for each tick: `for n, value in every(100, x) do`, `n` counting from 1. It ends with
---`:close()` or when its task is closed while it waits. Leaving the loop with `break` does not stop the interval (Lua
---has no to-be-closed variables): call `:close()`.
---@generic T
---@param ms number
---@param value? T
---@param options? TimerOptions
---@return IntervalIterator
function timer.every(ms, value, options) end

return timer
