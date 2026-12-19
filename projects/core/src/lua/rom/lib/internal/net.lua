-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The datagram layer under `dgram` and `dns` (internal/net.ts in Lua): the same wire format, so JS and Lua computers
--- (and programs) talk to each other; and the modem helpers `rednet` and `gps` use for CC: Tweaked's wire format. Datagrams travel as modem messages on one channel (CHANNEL):
---
---   { dgram = 1, src = <computer id>, dst = <computer id | BROADCAST>, sport, dport, id, ttl, data }
---
--- (src, id) names a datagram; a receiver drops a second copy. `ttl` is how many more times a repeater may pass it on.
--- Only modems on the computer's own sides are used (`net.modems` narrows them); a distance is only reported for
--- wireless modems. There is no authentication: `src` and `id` can be forged by anyone on the network.

local system = require("system")
local peripheral = require("peripheral")
local config = require("config")
local loop = require("internal/loop")
local timers = require("internal/timer")

local net = {}

net.CHANNEL = 65533
net.BROADCAST = -1
net.DEFAULT_TTL = 8
net.MAX_PORT = 65535
net.ECHO_PORT = 7
net.DNS_PORT = 53
net.DnsMessage = { QUERY = "q", ANSWER = "a" }
--- The event that hands a datagram to the listeners of this computer (shared with JS's).
net.LOOPBACK = "net_loopback"

local SIDES = { "top", "bottom", "left", "right", "front", "back" }
local SEEN_LIMIT = 512
local MAX_SAFE_INTEGER = 9007199254740991

net.cfg = config.define("net", {
    modems = {
        type = "any", default = "all",
        description = "The modems networking uses: 'all', or an array of device ids (monitor_… style, e.g. 'modem_3').",
        validate = function(value)
            if value == "all" then return nil end
            if type(value) ~= "table" then return "must be 'all' or an array of device ids" end
            local n = 0
            for _ in pairs(value) do n = n + 1 end
            if n ~= #value then return "must be 'all' or an array of device ids" end
            for _, id in ipairs(value) do
                if type(id) ~= "string" then return "must be 'all' or an array of device ids" end
            end
            return nil
        end,
    },
    timeout = {
        type = "number", default = 1, min = 0,
        description = "Seconds a hostname lookup waits for the network to answer.",
    },
})

function net.computerId()
    return system.getComputerID()
end

local function isCount(value, min, max)
    return type(value) == "number" and value == math.floor(value) and value >= min and value <= max
end

--- The datagram in a modem message, or nil if it is anything else.
function net.parse(channel, message)
    if channel ~= net.CHANNEL or type(message) ~= "table" then return nil end
    local p = message
    if p.dgram ~= 1 or not isCount(p.src, 0, MAX_SAFE_INTEGER) or not isCount(p.dport, 0, net.MAX_PORT)
        or not isCount(p.sport, 0, net.MAX_PORT) or not isCount(p.id, 0, MAX_SAFE_INTEGER) or not isCount(p.ttl, 0, 255)
        or not (p.dst == net.BROADCAST or isCount(p.dst, 0, MAX_SAFE_INTEGER)) then
        return nil
    end
    return p
end

local SELECTION_CACHE_SECONDS = 1
local selectionAt = -math.huge
local selection = "all"

--- The modems `net.modems` selects: "all", or a set of device ids (read from the config at most once a second).
local function selected()
    local now = system.clock()
    if now - selectionAt >= SELECTION_CACHE_SECONDS or now < selectionAt then
        local setting = net.cfg:get("modems")
        if setting == "all" then
            selection = "all"
        else
            selection = {}
            for _, entry in ipairs(setting) do
                local device = peripheral.get(entry)
                selection[device and device.id or entry] = true
            end
        end
        selectionAt = now
    end
    return selection
end

--- The ids of the modems on this computer's own sides (the ones `net.modems` selects, if it narrows them).
function net.modems()
    local wanted = selected()
    local found, seen = {}, {}
    for _, side in ipairs(SIDES) do
        local id = peripheral.getDeviceOn(side)
        if id ~= nil and not seen[id] and peripheral.hasType(id, "modem") and (wanted == "all" or wanted[id]) then
            seen[id] = true
            found[#found + 1] = id
        end
    end
    return found
end

--- Whether `id` is a selected modem on one of this computer's sides (messages of other modems are not ours).
function net.isOwn(id)
    if type(id) ~= "string" then return false end
    local wanted = selected()
    if wanted ~= "all" and not wanted[id] then return false end
    for _, side in ipairs(SIDES) do
        if peripheral.getDeviceOn(side) == id then return true end
    end
    return false
end

local wirelessCache = {}

function net.isWireless(id)
    local known = wirelessCache[id]
    if known == nil then
        local ok, result = pcall(peripheral.call, id, "isWireless")
        if not ok then return false end
        known = result == true
        wirelessCache[id] = known
    end
    return known
end

local function message(err)
    return type(err) == "table" and err.message or tostring(err)
end

--- Open a channel (the datagram channel by default) on the modems: `{ ids, failed = { { id, message } } }`.
function net.openChannel(channel)
    channel = channel or net.CHANNEL
    local result = { ids = {}, failed = {} }
    for _, id in ipairs(net.modems()) do
        local ok, err = pcall(function()
            if not peripheral.call(id, "isOpen", channel) then peripheral.call(id, "open", channel) end
            net.isWireless(id)
        end)
        if ok then
            result.ids[#result.ids + 1] = id
        else
            result.failed[#result.failed + 1] = { id = id, message = message(err) }
        end
    end
    return result
end

--- How often listeners look whether the channel is still open (seconds): a program may have closed it.
local REOPEN_SECONDS = 5

--- Keep a channel (the datagram channel by default) open while the caller listens; returns the function that stops it.
function net.keepOpen(channel)
    local timer = timers.every(REOPEN_SECONDS * 1000, function() net.openChannel(channel) end)
    timer:unref()
    return function() timer:cancel() end
end

--- The datagrams seen, to drop copies: `check(packet)` says whether it was seen before and remembers it.
local function newSeen()
    local keys, order, first = {}, {}, 1
    return function(packet)
        local key = packet.src .. ":" .. packet.id
        if keys[key] then return true end
        keys[key] = true
        order[#order + 1] = key
        if #order - first + 1 > SEEN_LIMIT then
            keys[order[first]] = nil
            order[first] = nil
            first = first + 1
        end
        return false
    end
end

local sent = newSeen()
local counter = math.random(0, 0x7fffffff)

function net.nextId()
    counter = (counter + 1) % MAX_SAFE_INTEGER
    return counter
end

function net.makePacket(dst, sport, dport, data, ttl)
    return { dgram = 1, src = net.computerId(), dst = dst, sport = sport, dport = dport, id = net.nextId(), ttl = ttl, data = data }
end

--- Send a datagram on every modem; returns the modems used (none: nothing was sent) and those that failed to open.
function net.transmit(packet)
    sent(packet)
    local result = net.openChannel()
    for _, id in ipairs(result.ids) do
        -- The modem may go away while sending.
        pcall(peripheral.call, id, "transmit", net.CHANNEL, net.CHANNEL, packet)
    end
    return result
end

--- Send a modem message on every modem (no channel needs to be open for that); returns the modems used.
function net.transmitRaw(channel, replyChannel, msg)
    local used = {}
    for _, id in ipairs(net.modems()) do
        -- The modem may go away while sending.
        if pcall(peripheral.call, id, "transmit", channel, replyChannel, msg) then used[#used + 1] = id end
    end
    return used
end

--- The distance a modem message came from: only a wireless modem measures one.
function net.distanceOf(side, distance)
    if distance ~= nil and net.isWireless(side) then return distance end
    return nil
end

--- Hand a datagram to the sockets of this computer; `origin` names the socket that sent it.
function net.loopback(packet, origin)
    system.emit(net.LOOPBACK, packet, origin)
end

--- Call `handler({ packet, distance }, origin)` for every datagram for this computer (to its id, or broadcast), also
--- those of the computer itself (loopback, with the sender's `origin`). Returns the function that stops it.
function net.listen(handler)
    local seen = newSeen()
    local own = net.computerId()
    local function onModem(side, channel, _, msg, distance)
        local packet = net.parse(channel, msg)
        if packet == nil or packet.src == own or not net.isOwn(side) then return end
        if packet.dst ~= net.BROADCAST and packet.dst ~= own then return end
        if seen(packet) then return end
        handler({ packet = packet, distance = net.distanceOf(side, distance) }, nil)
    end
    local function onLoopback(packet, origin)
        if type(packet) ~= "table" or (packet.dst ~= net.BROADCAST and packet.dst ~= own) then return end
        -- Emitted by another process, this runs as one of its listeners: the immediate makes it a task of our own.
        timers.immediate(function() handler({ packet = packet, distance = nil }, origin) end)
    end
    system.on("modem_message", onModem)
    system.on(net.LOOPBACK, onLoopback)
    local stopKeeping = net.keepOpen()
    return function()
        system.off("modem_message", onModem)
        system.off(net.LOOPBACK, onLoopback)
        stopKeeping()
    end
end

--- Pass datagrams on, as a repeater: everything heard on a modem (not for the first time, and not our own) is sent
--- again with one hop less, on every modem. Returns the function that stops it.
function net.relay()
    local own = net.computerId()
    net.openChannel()
    local function onModem(side, channel, _, msg)
        local packet = net.parse(channel, msg)
        if packet == nil or packet.src == own or packet.ttl <= 0 or not net.isOwn(side) then return end
        if sent(packet) then return end
        local copy = {}
        for k, v in pairs(packet) do copy[k] = v end
        copy.ttl = packet.ttl - 1
        net.transmit(copy)
    end
    system.on("modem_message", onModem)
    local stopKeeping = net.keepOpen()
    -- The listeners are no work in the eyes of the loop: a repeater holds the process open itself.
    local handle = loop.handle()
    return function()
        system.off("modem_message", onModem)
        stopKeeping()
        loop.handleClose(handle)
    end
end

return net
