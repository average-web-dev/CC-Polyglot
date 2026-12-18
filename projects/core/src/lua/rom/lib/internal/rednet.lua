-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The core of `rednet` and `rednet/async` (internal/rednet.ts in Lua). CC: Tweaked's wire format since 20.7, so
--- CraftOS computers (CC's own rednet), JS and Lua programs talk to each other. A message is a modem message
---
---   { nMessageID, nRecipient, nSender, message, sProtocol }
---
--- sent on the recipient's channel (`id % MAX_ID_CHANNELS`, or CHANNEL_BROADCAST) and again on CHANNEL_REPEAT for
--- repeaters, with the sender's id channel as the reply channel. We receive on CHANNEL_REPEAT alone (internal/net
--- keeps it open): CC's senders copy every message there. A message counts once (its id, remembered DEDUP_SECONDS).
--- Host lookups are CC's: protocol "dns", `{ sType = "lookup", sProtocol, sHostname? }` broadcast, answered with
--- `{ sType = "lookup response", sProtocol, sHostname }` to the asker; `receive` sees them too, as in CC. Messages to
--- this computer (its id, or a broadcast) also reach the computer's other programs (event LOOPBACK, shared with JS).
---
--- A message goes to the first `receive` waiting for it, else to the "message" listeners, else into a queue (the last
--- QUEUE_LIMIT messages). Lua's form is CC's: a message is `sender, message, protocol, distance`. The program stays
--- alive while there are listeners, waiters or hosted names. The waiting functions wait in the calling task.

local system = require("system")
local loop = require("internal/loop")
local net = require("internal/net")
local lookupModule = require("internal/lookup")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local EventEmitter = require("events").EventEmitter
local timers = require("internal/timer")

local M = {}

--- The channel of messages to every computer.
M.CHANNEL_BROADCAST = 65535
--- The channel repeaters listen on; every message is copied there (the datagram channel of internal/net too).
M.CHANNEL_REPEAT = net.CHANNEL
--- How many channels rednet reserves for computer ids: a computer's channel is its id modulo this.
M.MAX_ID_CHANNELS = 65500
--- The event that hands a message to the other programs of this computer (shared with JS's).
M.LOOPBACK = "rednet_loopback"

local DNS_PROTOCOL = "dns"
local LOOKUP_REQUEST, LOOKUP_RESPONSE = "lookup", "lookup response"
local QUEUE_LIMIT = 256
--- How long a receiver remembers a message id (seconds; CC's rednet), and a repeater (CC's repeat).
local DEDUP_SECONDS, RELAY_SECONDS = 9.5, 30
local MAX_MESSAGE_ID = 2147483647

local shared

local function isId(value)
    return type(value) == "number" and value == math.floor(value) and value >= 0
end

--- The message ids seen in the last `seconds`: `check(id)` says whether it was seen and remembers it.
local function recentIds(seconds)
    local at, order, first = {}, {}, 1
    return function(id)
        local now = system.clock()
        while first <= #order do
            local old = order[first]
            local when = at[old]
            if when ~= nil and now - when < seconds and now >= when then break end
            at[old], order[first] = nil, nil
            first = first + 1
        end
        if at[id] ~= nil then return true end
        at[id] = now
        order[#order + 1] = id
        return false
    end
end

--- The rednet message in a modem message (CC's checks: numeric id, sender and recipient), or nil.
function M.parseWire(msg)
    if type(msg) ~= "table" then return nil end
    if not isId(msg.nMessageID) or not isId(msg.nRecipient) or not isId(msg.nSender) then return nil end
    return msg
end

local function channelOf(recipient)
    if recipient == M.CHANNEL_BROADCAST then return M.CHANNEL_BROADCAST end
    return recipient % M.MAX_ID_CHANNELS
end

local function refresh(st)
    local busy = next(st.waiters) ~= nil or next(st.lookups) ~= nil or next(st.hosted) ~= nil
        or st.emitter:listenerCount("message") > 0
    loop.handleRef(st.handle, busy)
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

local sendWire

local function lookupMessage(st, sender, dns)
    local protocol = dns.sProtocol
    if type(protocol) ~= "string" then return end
    if dns.sType == LOOKUP_REQUEST then
        local names = st.hosted[protocol]
        if names == nil then return end
        local wanted = type(dns.sHostname) == "string" and dns.sHostname or nil
        for name in pairs(names) do
            if wanted == nil or wanted == name then
                sendWire(st, sender, { sType = LOOKUP_RESPONSE, sProtocol = protocol, sHostname = name }, DNS_PROTOCOL)
            end
        end
    elseif dns.sType == LOOKUP_RESPONSE and type(dns.sHostname) == "string" then
        for lookup in pairs(st.lookups) do
            if lookup.protocol == protocol and (lookup.name == nil or lookup.name == dns.sHostname) then
                lookup.found(sender)
            end
        end
    end
end

local function receiveWire(st, wire, distance)
    local protocol = type(wire.sProtocol) == "string" and wire.sProtocol or nil
    if protocol == DNS_PROTOCOL and type(wire.message) == "table" then lookupMessage(st, wire.nSender, wire.message) end
    deliver(st, { sender = wire.nSender, message = wire.message, protocol = protocol, distance = distance })
end

--- Send a message as CC's rednet does; whether a modem sent it (or it went to this computer).
function sendWire(st, recipient, message, protocol)
    local own = net.computerId()
    local wire = {
        nMessageID = math.random(1, MAX_MESSAGE_ID), nRecipient = recipient, nSender = own,
        message = message, sProtocol = protocol,
    }
    st.seen(wire.nMessageID)
    if recipient == own then
        timers.immediate(function() receiveWire(st, wire, nil) end)
        system.emit(M.LOOPBACK, wire)
        return true
    end
    if recipient == M.CHANNEL_BROADCAST then system.emit(M.LOOPBACK, wire) end
    local reply = own % M.MAX_ID_CHANNELS
    local used = net.transmitRaw(channelOf(recipient), reply, wire)
    net.transmitRaw(M.CHANNEL_REPEAT, reply, wire)
    return #used > 0
end

--- This program's state: its listeners, queue, waiters and hosted names.
function M.state()
    if shared ~= nil then return shared end
    local st = {
        emitter = EventEmitter.new(), queue = {}, waiters = {}, waiterOrder = {}, lookups = {}, hosted = {},
        seen = recentIds(DEDUP_SECONDS),
    }
    local own = net.computerId()
    local function accept(msg, distance)
        local wire = M.parseWire(msg)
        if wire == nil or (wire.nRecipient ~= own and wire.nRecipient ~= M.CHANNEL_BROADCAST) then return end
        if st.seen(wire.nMessageID) then return end
        receiveWire(st, wire, distance)
    end
    system.on("modem_message", function(side, channel, _, msg, distance)
        if channel == M.CHANNEL_REPEAT and net.isOwn(side) then accept(msg, net.distanceOf(side, distance)) end
    end)
    -- Emitted by another process, this runs as one of its listeners: the immediate makes it a task of our own.
    system.on(M.LOOPBACK, function(msg) timers.immediate(function() accept(msg, nil) end) end)
    net.openChannel(M.CHANNEL_REPEAT)
    net.keepOpen(M.CHANNEL_REPEAT)
    st.handle = loop.handle()
    loop.handleRef(st.handle, false)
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

--- The id `target` names, or nil if no computer has that name.
local function address(target)
    if type(target) == "number" then
        validators.validateInteger(target, "target", 0)
        return target
    end
    validators.validateString(target, "target")
    if string.find(target, "^%d+$") then return tonumber(target) end
    return lookupModule.toip(target)
end

local function checkProtocol(protocol)
    if protocol ~= nil then validators.validateString(protocol, "protocol") end
end

--- Send a message to a computer (id or hostname); whether it went out (not whether it arrived).
function M.send(target, message, protocol)
    checkProtocol(protocol)
    local to = address(target)
    if to == nil then return false end
    return sendWire(M.state(), to, message, protocol)
end

--- Send a message to every computer in range (and to this computer's other programs).
function M.broadcast(message, protocol)
    checkProtocol(protocol)
    return sendWire(M.state(), M.CHANNEL_BROADCAST, message, protocol)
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
        -- This program's own hosts count first, as in CC; the request reaches the computer's other programs.
        local mine = st.hosted[protocol]
        if mine ~= nil and (name == nil or mine[name]) then lookup.found(net.computerId()) end
        if finished then return end
        sendWire(st, M.CHANNEL_BROADCAST, { sType = LOOKUP_REQUEST, sProtocol = protocol, sHostname = name }, DNS_PROTOCOL)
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

--- Pass rednet messages on, as CC's `repeat` does: a message heard on CHANNEL_REPEAT for the first time is sent again
--- on CHANNEL_REPEAT and on its recipient's channel, on every modem. Returns the function that stops it; the caller
--- holds the process open (internal/net's `relay` does).
function M.relay()
    local seen = recentIds(RELAY_SECONDS)
    net.openChannel(M.CHANNEL_REPEAT)
    local function onModem(side, channel, reply, msg)
        if channel ~= M.CHANNEL_REPEAT or not net.isOwn(side) or type(msg) ~= "table" then return end
        -- CC's repeat asks for no sender.
        if not isId(msg.nMessageID) or not isId(msg.nRecipient) or seen(msg.nMessageID) then return end
        net.transmitRaw(M.CHANNEL_REPEAT, reply, msg)
        net.transmitRaw(channelOf(msg.nRecipient), reply, msg)
    end
    system.on("modem_message", onModem)
    local stopKeeping = net.keepOpen(M.CHANNEL_REPEAT)
    return function()
        system.off("modem_message", onModem)
        stopKeeping()
    end
end

return M
