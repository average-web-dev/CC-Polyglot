-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `events`: a small emitter (events.ts and internal/emitter.ts in Lua, trimmed to Lua's form in L7, as luvit's
--- `Emitter`): `on`, `once`, `off`, `emit`, `listenerCount`, `removeAllListeners`. The module is a table with the class
--- `EventEmitter` and the helpers `events.once` / `events.on` for tasks. Listeners run synchronously, in the order they
--- were added, with the emitted arguments.

local errors = require("internal/errors")
local validators = require("internal/validators")
local async = require("internal/async")
local timers = require("internal/timer")

local M = {}

local EventEmitter = {}
EventEmitter.__index = EventEmitter
M.EventEmitter = EventEmitter

--- A new emitter. A subclass (`setmetatable(Class, { __index = EventEmitter })`) need not call it: the state is made
--- on first use.
function EventEmitter.new()
    return setmetatable({ _events = {} }, EventEmitter)
end

local function events(self)
    local table_ = rawget(self, "_events")
    if table_ == nil then
        table_ = {}
        rawset(self, "_events", table_)
    end
    return table_
end

local function add(self, event, fn, once)
    validators.validateFunction(fn, "listener")
    local all = events(self)
    if all.newListener ~= nil then self:emit("newListener", event, fn) end
    local list = all[event]
    if list == nil then
        list = {}
        all[event] = list
    end
    local entry = { fn = fn, once = once }
    list[#list + 1] = entry
    return self
end

function EventEmitter:on(event, listener) return add(self, event, listener, false) end
function EventEmitter:once(event, listener) return add(self, event, listener, true) end

function EventEmitter:off(event, listener)
    validators.validateFunction(listener, "listener")
    local all = events(self)
    local list = all[event]
    if list == nil then return self end
    for i = #list, 1, -1 do
        if list[i].fn == listener then
            table.remove(list, i)
            if #list == 0 then all[event] = nil end
            if all.removeListener ~= nil then self:emit("removeListener", event, listener) end
            break
        end
    end
    return self
end

function EventEmitter:removeAllListeners(event)
    if event == nil then rawset(self, "_events", {}) else events(self)[event] = nil end
    return self
end

--- Call the listeners of `event`; whether there were any. An "error" nobody listens to is raised.
function EventEmitter:emit(event, ...)
    local all = events(self)
    local list = all[event]
    if list == nil or #list == 0 then
        if event == "error" then
            local err = ...
            if type(err) == "table" and err.message ~= nil then error(err, 0) end
            errors.raise(errors.new("Error", "ERR_UNHANDLED_ERROR",
                "Unhandled error. (" .. errors.describeValue(err) .. ")", 2))
        end
        return false
    end
    for _, entry in ipairs({ table.unpack(list) }) do
        local live = true
        if entry.once then
            live = false
            for i, current in ipairs(list) do
                if current == entry then
                    table.remove(list, i)
                    live = true
                    break
                end
            end
            if #list == 0 and all[event] == list then all[event] = nil end
        end
        if live then entry.fn(...) end
    end
    return true
end

function EventEmitter:listenerCount(event)
    local list = events(self)[event]
    return list and #list or 0
end

-- ── Helpers ──────────────────────────────────────────────────────────────────────

local function checkEmitter(emitter)
    validators.validateTable(emitter, "emitter")
    validators.validateFunction(emitter.on, "emitter.on")
end

local function remove(emitter, event, listener)
    if type(emitter.off) == "function" then emitter:off(event, listener) end
end

--- `options.timeout`: the most milliseconds to wait (as `async.timeout`), or nil.
local function timeoutOf(options)
    if options == nil then return nil end
    validators.validateTable(options, "options")
    if options.timeout ~= nil then
        validators.validateNumber(options.timeout, "options.timeout")
        if options.timeout < 0 then errors.raise(errors.outOfRange("options.timeout", ">= 0", options.timeout, 3)) end
    end
    return options.timeout
end

local function timedOut(event, ms)
    return errors.new("Error", "ERR_TIMEOUT", "no '" .. tostring(event) .. "' event within " .. ms .. " ms", 1)
end

--- Wait in a task for the next `event` of `emitter`; its arguments, or nil and an `ERR_TIMEOUT` error when
--- `options.timeout` milliseconds pass first. Raises the error if the emitter emits "error" first (unless `event` is
--- "error").
function M.once(emitter, event, options)
    checkEmitter(emitter)
    local ms = timeoutOf(options)
    local result = table.pack(async.await(1, function(callback)
        local onEvent, onError, timer
        local function cleanup()
            if timer ~= nil then timer:cancel() end
            remove(emitter, event, onEvent)
            if event ~= "error" then remove(emitter, "error", onError) end
        end
        if ms ~= nil then
            timer = timers.after(ms, function()
                cleanup()
                callback(nil, timedOut(event, ms))
            end)
        end
        onEvent = function(...)
            cleanup()
            callback(true, ...)
        end
        onError = function(err)
            cleanup()
            callback(false, err)
        end
        emitter:on(event, onEvent)
        if event ~= "error" then emitter:on("error", onError) end
        return { close = cleanup }
    end))
    if result[1] == nil then return nil, result[2] end
    if not result[1] then error(result[2], 0) end
    return table.unpack(result, 2, result.n)
end

--- An iterator over every `event` of `emitter` from now on, for a task: `for args in events.on(e, "data") do`, each
--- `args` the event's arguments (a list with `n`). It ends with `:close()`; an "error" of the emitter is raised by the
--- next step. Events that come faster than they are taken are queued. Closing its task while it waits closes it too;
--- Lua has no to-be-closed variables, so leaving the loop with `break` does not. With `options.timeout`, a wait of more
--- than that many milliseconds closes it (the loop ends).
function M.on(emitter, event, options)
    checkEmitter(emitter)
    local ms = timeoutOf(options)
    local queued, first, last = {}, 1, 0
    local waiter, failure, done = nil, nil, false
    local onEvent, onError

    local function wakeWaiter()
        if waiter ~= nil then
            local w = waiter
            waiter = nil
            w()
        end
    end
    local function finish()
        if done then return end
        done = true
        remove(emitter, event, onEvent)
        if event ~= "error" then remove(emitter, "error", onError) end
    end
    onEvent = function(...)
        last = last + 1
        queued[last] = table.pack(...)
        wakeWaiter()
    end
    onError = function(err)
        finish()
        failure = { err }
        wakeWaiter()
    end

    local iterator = {}
    function iterator:close()
        finish()
        queued, first, last = {}, 1, 0
        wakeWaiter()
    end
    setmetatable(iterator, {
        __call = function()
            while true do
                if first <= last then
                    local args = queued[first]
                    queued[first] = nil
                    first = first + 1
                    return args
                end
                if failure ~= nil then
                    local err = failure[1]
                    failure = nil
                    error(err, 0)
                end
                if done then return nil end
                -- A task closed while it waits closes the iterator: nothing else would.
                async.await(1, function(callback)
                    local timer
                    waiter = function()
                        if timer ~= nil then timer:cancel() end
                        callback()
                    end
                    if ms ~= nil then timer = timers.after(ms, function() iterator:close() end) end
                    return { close = function()
                        if timer ~= nil then timer:cancel() end
                        waiter = nil
                        iterator:close()
                    end }
                end)
            end
        end,
    })

    emitter:on(event, onEvent)
    if event ~= "error" then emitter:on("error", onError) end
    return iterator
end

return M
