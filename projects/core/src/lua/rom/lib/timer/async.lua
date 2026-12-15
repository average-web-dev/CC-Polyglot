-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `timer/async` (`timer.async`; JS's `timers/promises`): timers that wait in a task. `options.ref = false` lets the
--- process end while one waits.
---
--- ```lua
--- timer.async.after(500)                               -- waits half a second (as async.sleep)
--- for n in timer.async.every(1000) do                  -- each second, n counting from 1
---     if n == 3 then break end
--- end
--- ```

local async = require("internal/async")
local errors = require("internal/errors")
local native = require("internal/timer")

local M = {}

local function isRef(options)
    if options == nil then return true end
    if type(options) ~= "table" then errors.raise(errors.invalidArgType("options", "table", options, 3)) end
    return options.ref ~= false
end

local function wait(start, ref)
    async.await(1, function(callback)
        local t = start(callback)
        if not ref then t:unref() end
        return { close = function() t:cancel() end }
    end)
end

--- Wait `ms` milliseconds; `value`.
function M.after(ms, value, options)
    local ref = isRef(options)
    if type(ms) ~= "number" then errors.raise(errors.invalidArgType("ms", "number", ms, 2)) end
    wait(function(callback) return native.after(ms, callback) end, ref)
    return value
end

--- Wait for the next turn of the loop; `value`.
function M.immediate(value, options)
    local ref = isRef(options)
    wait(function(callback) return native.immediate(callback) end, ref)
    return value
end

--- An iterator that waits for each tick of an interval: `for n, value in timer.async.every(100, x) do`, `n` counting
--- from 1. Ticks that come before they are taken are kept. Leaving the loop with `break` stops the interval at the
--- iterator's next call only: call `:close()`, or let its task end.
function M.every(ms, value, options)
    local ref = isRef(options)
    if type(ms) ~= "number" then errors.raise(errors.invalidArgType("ms", "number", ms, 2)) end
    local fired, count, done = 0, 0, false
    local waiter = nil
    local function wakeWaiter()
        if waiter ~= nil then
            local w = waiter
            waiter = nil
            w()
        end
    end
    local interval = native.every(ms, function()
        fired = fired + 1
        wakeWaiter()
    end)
    if not ref then interval:unref() end

    local iterator = {}
    function iterator:close()
        done = true
        interval:cancel()
        wakeWaiter()
    end
    return setmetatable(iterator, {
        __call = function()
            while not done do
                if fired > 0 then
                    fired = fired - 1
                    count = count + 1
                    return count, value
                end
                -- A task closed while it waits closes the iterator: nothing else would.
                async.await(1, function(callback)
                    waiter = callback
                    return { close = function()
                        waiter = nil
                        iterator:close()
                    end }
                end)
            end
            return nil
        end,
    })
end

return M
