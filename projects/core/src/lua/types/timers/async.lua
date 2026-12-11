-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta timers/async

---Timers that wait in a task (JS's `timers/promises`).
---@class TimersAsyncModule
---@field scheduler { wait: fun(delay: number, options?: TimerOptions), yield: fun() } Wait `delay` ms; wait for the next turn.
local timers = {}

---@class TimerOptions
---@field ref? boolean false: the process may end while it waits.

---An iterator over the ticks of an interval (`setInterval`): each step waits for the next tick; its count from 1 and
---the value; nil once closed.
---@class IntervalIterator
---@overload fun(): integer|nil, any
local IntervalIterator = {}

---Stop the interval, end the loop.
function IntervalIterator:close() end

---Wait `delay` ms; `value`.
---@generic T
---@param delay? number
---@param value? T
---@param options? TimerOptions
---@return T
function timers.setTimeout(delay, value, options) end

---Wait for the next turn of the loop; `value`.
---@generic T
---@param value? T
---@param options? TimerOptions
---@return T
function timers.setImmediate(value, options) end

---An iterator that waits for each tick: `for i, value in setInterval(100, x) do`, `i` counting from 1. It ends with
---`:close()` or when its task is closed while it waits. Leaving the loop with `break` does not stop the interval (Lua
---has no to-be-closed variables): call `:close()`.
---@generic T
---@param delay? number
---@param value? T
---@param options? TimerOptions
---@return IntervalIterator
function timers.setInterval(delay, value, options) end

return timers
