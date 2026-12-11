-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `events`: Node's EventEmitter (events.ts and internal/emitter.ts in Lua). The module is a table with the class
--- `EventEmitter` and the helpers: in Lua the class's methods (`emitter:once`) and the helpers (`events.once`) would
--- share one table. Listeners run synchronously, in the order they were added, with the emitted arguments.

local errors = require("internal/errors")
local validators = require("internal/validators")
local async = require("internal/async")

local M = { defaultMaxListeners = 10 }

--- Listeners of this key see every "error" before the "error" listeners do, without handling it.
M.errorMonitor = setmetatable({}, { __tostring = function() return "events.errorMonitor" end })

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

local function add(self, event, fn, once, prepend)
    validators.validateFunction(fn, "listener")
    local all = events(self)
    if all.newListener ~= nil then self:emit("newListener", event, fn) end
    local list = all[event]
    if list == nil then
        list = {}
        all[event] = list
    end
    local entry = { fn = fn, once = once }
    if prepend then table.insert(list, 1, entry) else list[#list + 1] = entry end
    return self
end

function EventEmitter:on(event, listener) return add(self, event, listener, false, false) end
function EventEmitter:prependListener(event, listener) return add(self, event, listener, false, true) end
function EventEmitter:once(event, listener) return add(self, event, listener, true, false) end
function EventEmitter:prependOnceListener(event, listener) return add(self, event, listener, true, true) end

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

EventEmitter.addListener = EventEmitter.on
EventEmitter.removeListener = EventEmitter.off

function EventEmitter:removeAllListeners(event)
    if event == nil then rawset(self, "_events", {}) else events(self)[event] = nil end
    return self
end

--- Call the listeners of `event`; whether there were any. An "error" nobody listens to is raised.
function EventEmitter:emit(event, ...)
    local all = events(self)
    if event == "error" and all[M.errorMonitor] ~= nil then self:emit(M.errorMonitor, ...) end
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

function EventEmitter:listeners(event)
    local out = {}
    for i, entry in ipairs(events(self)[event] or {}) do out[i] = entry.fn end
    return out
end

function EventEmitter:eventNames()
    local out = {}
    for name in pairs(events(self)) do out[#out + 1] = name end
    return out
end

function EventEmitter:setMaxListeners(n)
    validators.validateInteger(n, "n", 0)
    rawset(self, "_maxListeners", n)
    return self
end

function EventEmitter:getMaxListeners()
    return rawget(self, "_maxListeners") or M.defaultMaxListeners
end

-- ── Helpers ──────────────────────────────────────────────────────────────────────

local function checkEmitter(emitter)
    validators.validateTable(emitter, "emitter")
    validators.validateFunction(emitter.on, "emitter.on")
end

local function remove(emitter, event, listener)
    if type(emitter.off) == "function" then
        emitter:off(event, listener)
    elseif type(emitter.removeListener) == "function" then
        emitter:removeListener(event, listener)
    end
end

--- Wait in a task for the next `event` of `emitter`; its arguments. Raises the error if the emitter emits "error"
--- first (unless `event` is "error").
function M.once(emitter, event)
    checkEmitter(emitter)
    local result = table.pack(async.await(1, function(callback)
        local onEvent, onError
        local function cleanup()
            remove(emitter, event, onEvent)
            if event ~= "error" then remove(emitter, "error", onError) end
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
    if not result[1] then error(result[2], 0) end
    return table.unpack(result, 2, result.n)
end

--- An iterator over every `event` of `emitter` from now on, for a task: `for args in events.on(e, "data") do`, each
--- `args` the event's arguments (a list with `n`). It ends with `:close()`; an "error" of the emitter is raised by the
--- next step. Events that come faster than they are taken are queued. Closing its task while it waits closes it too;
--- Lua has no to-be-closed variables, so leaving the loop with `break` does not.
function M.on(emitter, event)
    checkEmitter(emitter)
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
                    waiter = callback
                    return { close = function()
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

--- The listeners of `event` on `emitter`.
function M.getEventListeners(emitter, event) return emitter:listeners(event) end

--- The listener limit of `emitter`.
function M.getMaxListeners(emitter) return emitter:getMaxListeners() end

--- Set the listener limit of the emitters, or with none, the default for new emitters.
function M.setMaxListeners(n, ...)
    if n == nil then n = M.defaultMaxListeners end
    validators.validateInteger(n, "n", 0)
    if select("#", ...) == 0 then
        M.defaultMaxListeners = n
    else
        for i = 1, select("#", ...) do select(i, ...):setMaxListeners(n) end
    end
end

--- Node's deprecated `events.listenerCount(emitter, event)`; use `emitter:listenerCount(event)`.
function M.listenerCount(emitter, event) return emitter:listenerCount(event) end

return M
