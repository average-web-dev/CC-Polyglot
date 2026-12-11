-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `timers/async`: timers that wait in a task (timers/promises.ts in Lua). `options.ref = false` lets the process
--- end while one waits.

local async = require("internal/async")
local errors = require("internal/errors")

local M = {}

local function isRef(options)
    if options == nil then return true end
    if type(options) ~= "table" then errors.raise(errors.invalidArgType("options", "table", options, 3)) end
    return options.ref ~= false
end

--- Wait `delay` ms; `value`.
function M.setTimeout(delay, value, options)
    local ref = isRef(options)
    async.await(1, function(callback)
        local timeout = setTimeout(callback, delay)
        if not ref then timeout:unref() end
        return { close = function() timeout:close() end }
    end)
    return value
end

--- Wait for the next turn of the loop; `value`.
function M.setImmediate(value, options)
    local ref = isRef(options)
    async.await(1, function(callback)
        local immediate = setImmediate(callback)
        if not ref then immediate:unref() end
        return { close = function() clearImmediate(immediate) end }
    end)
    return value
end

--- An iterator that waits for each tick of an interval: `for i, value in setInterval(100, x) do`, `i` counting from 1.
--- Ticks that come before they are taken are kept. It ends with `:close()` or when its task is closed while it
--- waits (`break` does not close it).
function M.setInterval(delay, value, options)
    local ref = isRef(options)
    local fired, count, done = 0, 0, false
    local waiter = nil
    local function wakeWaiter()
        if waiter ~= nil then
            local w = waiter
            waiter = nil
            w()
        end
    end
    local interval = setInterval(function()
        fired = fired + 1
        wakeWaiter()
    end, delay)
    if not ref then interval:unref() end

    local iterator = {}
    function iterator:close()
        done = true
        interval:close()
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

--- `scheduler.wait(delay)` and `scheduler.yield()`.
M.scheduler = {
    wait = function(delay, options) M.setTimeout(delay, nil, options) end,
    yield = function() M.setImmediate() end,
}

return M
