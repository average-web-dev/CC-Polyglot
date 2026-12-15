-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The core of `rednet` and `rednet/async` (internal/rednet.ts in Lua, the same wire messages, so JS and Lua programs
--- talk to each other). One dgram socket per program (port REDNET_PORT, `reuseAddr`). The `data` of a datagram:
---
---   { rednet = "msg", protocol?, message }        a message
---   { rednet = "lookup", protocol, name? }        who hosts this protocol (and name)?
---   { rednet = "host", protocol, name }           an answer to a lookup
---
--- A message goes to the first `receive` waiting for it, else to the "message" listeners, else into a queue (the
--- last QUEUE_LIMIT messages). Lua's form is CC's: a message is `sender, message, protocol, distance`. The socket keeps the program alive while there are listeners, waiters or hosted names.
--- The waiting functions wait in the calling task.

local dgram = require("internal/dgram_socket")
local net = require("internal/net")
local lookupModule = require("internal/lookup")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local EventEmitter = require("events").EventEmitter
local timers = require("internal/timer")

local M = {}

M.REDNET_PORT = 1024
local QUEUE_LIMIT = 256

local shared


local function refresh(st)
    local busy = next(st.waiters) ~= nil or next(st.lookups) ~= nil or next(st.hosted) ~= nil
        or st.emitter:listenerCount("message") > 0
    if busy then st.socket:ref() else st.socket:unref() end
end

local function deliver(st, message)
    for _, waiter in ipairs(st.waiterOrder) do
        if st.waiters[waiter] and waiter.matches(message) then
            waiter.done(message)
            return
        end
    end
    if st.emitter:listenerCount("message") > 0 then
        st.emitter:emit("message", message.sender, message.message, message.protocol, message.distance)
        return
    end
    st.queue[#st.queue + 1] = message
    if #st.queue > QUEUE_LIMIT then table.remove(st.queue, 1) end
end

local function receiveWire(st, data, rinfo)
    if type(data) ~= "table" then return end
    local sender = tonumber(rinfo.address)
    local protocol = type(data.protocol) == "string" and data.protocol or nil
    if data.rednet == "msg" then
        deliver(st, { sender = sender, message = data.message, protocol = protocol, distance = rinfo.distance })
    elseif data.rednet == "lookup" and protocol ~= nil then
        local names = st.hosted[protocol]
        if names == nil then return end
        local wanted = type(data.name) == "string" and data.name or nil
        for name in pairs(names) do
            if wanted == nil or wanted == name then
                st.socket:send({ rednet = "host", protocol = protocol, name = name }, rinfo.port, rinfo.address, function() end)
            end
        end
    elseif data.rednet == "host" and protocol ~= nil and type(data.name) == "string" then
        for lookup in pairs(st.lookups) do
            if lookup.protocol == protocol and (lookup.name == nil or lookup.name == data.name) then
                lookup.found(sender, data.name)
            end
        end
    end
end

--- This program's state: its socket, queue, waiters and hosted names.
function M.state()
    if shared ~= nil then return shared end
    local st = {
        emitter = EventEmitter.new(), queue = {}, waiters = {}, waiterOrder = {}, lookups = {}, hosted = {},
    }
    st.socket = dgram.createSocket({ type = "udp4", reuseAddr = true })
    st.socket:on("error", function() --[[ a datagram that could not go out is a lost message ]] end)
    st.socket:on("message", function(data, rinfo) receiveWire(st, data, rinfo) end)
    st.socket:bind(M.REDNET_PORT)
    st.socket:unref()
    shared = st
    return st
end

function M.events()
    return M.state().emitter
end

--- Called after listeners were added or removed.
function M.refresh()
    refresh(M.state())
end

--- The id `target` names as a string, or nil if no computer has that name.
local function address(target)
    if type(target) == "number" then return tostring(math.floor(target)) end
    validators.validateString(target, "target")
    if string.find(target, "^%d+$") then return target end
    local id = lookupModule.toip(target)
    return id ~= nil and tostring(id) or nil
end

local function wire(protocol, message)
    if protocol ~= nil then validators.validateString(protocol, "protocol") end
    return { rednet = "msg", protocol = protocol, message = message }
end

local function sendTo(target, data)
    local socket = M.state().socket
    local err = async.await(1, function(settle) socket:send(data, M.REDNET_PORT, target, settle) end)
    return err == nil
end

--- Send a message to a computer (id or hostname); whether it went out (not whether it arrived).
function M.send(target, message, protocol)
    local data = wire(protocol, message)
    local to = address(target)
    if to == nil then return false end
    return sendTo(to, data)
end

--- Send a message to every computer in range.
function M.broadcast(message, protocol)
    local data = wire(protocol, message)
    M.state().socket:setBroadcast(true)
    return sendTo(dgram.BROADCAST, data)
end

local function unpackMessage(message)
    if message == nil then return nil end
    return message.sender, message.message, message.protocol, message.distance
end

--- The next message that matches `protocol` and `from`, from the queue or as it arrives: `sender, message, protocol,
--- distance`, or nil after `timeout` seconds (without one it waits for ever). As CC's, `receive(timeout)` works too.
function M.receive(protocol, timeout, from)
    if type(protocol) == "number" and timeout == nil then protocol, timeout = nil, protocol end
    if protocol ~= nil then validators.validateString(protocol, "protocol") end
    if timeout ~= nil then validators.validateNumber(timeout, "timeout") end
    if from ~= nil then validators.validateNumber(from, "from") end
    local st = M.state()
    local function matches(message)
        return (protocol == nil or message.protocol == protocol) and (from == nil or message.sender == from)
    end
    for i, message in ipairs(st.queue) do
        if matches(message) then return unpackMessage(table.remove(st.queue, i)) end
    end
    return unpackMessage(async.await(1, function(settle)
        local timer
        local waiter = { matches = matches }
        function waiter.done(message)
            if timer ~= nil then timer:cancel() end
            st.waiters[waiter] = nil
            for i, w in ipairs(st.waiterOrder) do
                if w == waiter then table.remove(st.waiterOrder, i) break end
            end
            refresh(st)
            settle(message)
        end
        if timeout ~= nil then timer = timers.after(timeout * 1000, function() waiter.done(nil) end) end
        st.waiters[waiter] = true
        st.waiterOrder[#st.waiterOrder + 1] = waiter
        refresh(st)
    end))
end

--- Answer lookups for `protocol` as `name`.
function M.host(protocol, name)
    validators.validateString(protocol, "protocol")
    validators.validateString(name, "name")
    local st = M.state()
    st.hosted[protocol] = st.hosted[protocol] or {}
    st.hosted[protocol][name] = true
    refresh(st)
end

--- Stop answering for `name` (every name of the protocol without one).
function M.unhost(protocol, name)
    validators.validateString(protocol, "protocol")
    local st = M.state()
    if name == nil then
        st.hosted[protocol] = nil
    else
        local names = st.hosted[protocol]
        if names ~= nil then
            names[name] = nil
            if next(names) == nil then st.hosted[protocol] = nil end
        end
    end
    refresh(st)
end

local function lookupOnce(protocol, name, all, timeout)
    local st = M.state()
    return async.await(1, function(settle)
        local found, timer, finished = {}, nil, false
        local lookup = { protocol = protocol, name = name }
        local function finish()
            if finished then return end
            finished = true
            if timer ~= nil then timer:cancel() end
            st.lookups[lookup] = nil
            refresh(st)
            settle(found)
        end
        function lookup.found(id)
            for _, known in ipairs(found) do if known == id then return end end
            found[#found + 1] = id
            if not all then finish() end
        end
        st.lookups[lookup] = true
        refresh(st)
        timer = timers.after(timeout * 1000, finish)
        -- This computer's own hosts count too.
        local mine = st.hosted[protocol]
        if mine ~= nil and (name == nil or mine[name]) then lookup.found(net.computerId()) end
        if finished then return end
        st.socket:setBroadcast(true)
        st.socket:send({ rednet = "lookup", protocol = protocol, name = name }, M.REDNET_PORT, dgram.BROADCAST, function() end)
    end)
end

--- The computers that host `protocol`: with a `name`, the first one that answers as that name (nil if none does);
--- without, the ids of all of them as several results, sorted, as CC's (waits for the whole timeout).
function M.lookup(protocol, name, options)
    validators.validateString(protocol, "protocol")
    if name ~= nil then validators.validateString(name, "name") end
    if options == nil then options = {} end
    local timeout = options.timeout
    if timeout == nil then timeout = net.cfg:get("timeout") end
    validators.validateNumber(timeout, "options.timeout")
    if timeout < 0 then errors.raise(errors.outOfRange("options.timeout", ">= 0", timeout, 2)) end
    local ids = lookupOnce(protocol, name, name == nil, timeout)
    if name ~= nil then return ids[1] end
    table.sort(ids)
    return table.unpack(ids, 1, #ids)
end


return M
