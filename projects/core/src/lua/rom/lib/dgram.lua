-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dgram`: Node's datagram sockets over modems (dgram.ts in Lua; the same wire format, so JS and Lua programs and
--- computers talk to each other). A computer's address is its id (`"3"` or `3`; a hostname works too, see `dns`), a
--- port is 0–65535 and has nothing to do with the modem channels.
---
---   local socket = dgram.createSocket("udp4")
---   socket:on("message", function(msg, rinfo) print(rinfo.address, rinfo.port, msg) end)
---   socket:bind(5000)
---   socket:send("hello", 5000, "3")
---
--- A message is any plain value (string, number, boolean, table), delivered as it was sent; `rinfo` has `address`
--- (the sender's id as a string), `family` ("computer"), `port`, `size`, `distance` (nil for another dimension, a
--- wired modem or the same computer) and `broadcast`. A bound socket keeps the program alive until it is closed or
--- `unref()`ed. Trust: the sender's address can be forged by anyone on the network.

local loop = require("internal/loop")
local net = require("internal/net")
local json = require("json")
local errors = require("internal/errors")
local validators = require("internal/validators")
local EventEmitter = require("events").EventEmitter

local dgram = {}

--- The address that reaches every computer (needs `setBroadcast(true)` on the sending socket).
dgram.BROADCAST = "broadcast"
local FAMILY = "computer"
local EPHEMERAL_MIN = 49152

local function dgramError(code, message)
    return errors.new("Error", code, message .. " (" .. code .. ")", 3)
end

local function notRunning()
    return errors.new("Error", "ERR_SOCKET_DGRAM_NOT_RUNNING", "Not running", 3)
end

local function badPort(port)
    return errors.new("RangeError", "ERR_SOCKET_BAD_PORT",
        "Port should be >= 0 and < 65536. Received " .. tostring(port) .. ".", 3)
end

local function isPort(value, min)
    return type(value) == "number" and value == math.floor(value) and value >= min and value <= net.MAX_PORT
end

--- A structured clone of a plain value: what another program (or computer) gets.
local function clone(value, seen)
    local kind = type(value)
    if kind == "nil" or kind == "boolean" or kind == "number" or kind == "string" then return value end
    if kind ~= "table" then
        errors.raise(errors.new("DataCloneError", "ERR_DATA_CLONE", "a " .. kind .. " could not be cloned", 2))
    end
    seen = seen or {}
    if seen[value] then
        errors.raise(errors.new("DataCloneError", "ERR_DATA_CLONE", "a table that contains itself could not be cloned", 2))
    end
    seen[value] = true
    local copy = {}
    for k, v in pairs(value) do copy[clone(k, seen)] = clone(v, seen) end
    seen[value] = nil
    return setmetatable(copy, getmetatable(value) == json.array_mt and json.array_mt or nil)
end

local function sizeOf(data)
    if type(data) == "string" then return #data end
    local ok, text = pcall(json.encode, data)
    return ok and #text or 0
end

--- Which sockets of this process are bound to which port.
local bound = {}
local nextSocketId = 0

local Socket = setmetatable({}, { __index = EventEmitter })
Socket.__index = Socket
dgram.Socket = Socket

--- A new socket (`createSocket` is the usual way). `options.reuseAddr`: several sockets may bind the same port.
function Socket.new(options)
    if options == nil then options = {} end
    validators.validateTable(options, "options")
    nextSocketId = nextSocketId + 1
    return setmetatable({
        _id = nextSocketId, _reuseAddr = options.reuseAddr == true, _port = nil, _stop = nil, _handle = nil,
        _refed = true, _closed = false, _broadcast = false, _ttl = net.DEFAULT_TTL,
    }, Socket)
end

function Socket:_attach(port)
    if port == 0 then
        for _ = 1, 100 do
            local candidate = math.random(EPHEMERAL_MIN, net.MAX_PORT)
            if bound[candidate] == nil then
                port = candidate
                break
            end
        end
        if port == 0 then errors.raise(dgramError("EADDRINUSE", "bind: no free port")) end
    end
    local users = bound[port]
    if users ~= nil then
        for other in pairs(users) do
            if not other._reuseAddr or not self._reuseAddr then
                errors.raise(dgramError("EADDRINUSE", "bind: address already in use :" .. port))
            end
        end
    else
        users = {}
        bound[port] = users
    end
    users[self] = true
    self._port = port
    self._stop = net.listen(function(received, origin) self:_receive(received, origin) end)
    -- If the program ends while the socket is open, the port is free again.
    self._handle = loop.handle(function() self:_release() end)
    if not self._refed then loop.handleRef(self._handle, false) end
end

function Socket:_receive(received, origin)
    local packet = received.packet
    if packet.dport ~= self._port or origin == self._id then return end
    self:emit("message", packet.data, {
        address = tostring(math.floor(packet.src)), family = FAMILY, port = packet.sport, size = sizeOf(packet.data),
        distance = received.distance, broadcast = packet.dst == net.BROADCAST,
    })
end

function Socket:_release()
    if self._stop ~= nil then
        self._stop()
        self._stop = nil
    end
    if self._port ~= nil then
        local users = bound[self._port]
        if users ~= nil then
            users[self] = nil
            if next(users) == nil then bound[self._port] = nil end
        end
        self._port = nil
    end
    if self._handle ~= nil then
        local handle = self._handle
        self._handle = nil
        loop.handleClose(handle)
    end
end

--- Open the modems' channel, then emit "listening" (later). If no modem can open it, an explicit bind fails with
--- "error"; an implicit one leaves that to the send.
function Socket:_announce(explicit)
    setImmediate(function()
        if self._port == nil then return end
        local opened = net.openChannel()
        if #opened.ids == 0 and #opened.failed > 0 then
            if not explicit then return end
            self:_release()
            local failed = opened.failed[1]
            self:emit("error", dgramError("ENOBUFS", "bind: " .. failed.id .. ": " .. failed.message))
        else
            self:emit("listening")
        end
    end)
end

--- Bind the socket to `port` (0 or nil: a free one): `bind(port?, callback?)`, `bind(port, address, callback?)` (the
--- address is this computer's anyway) or `bind({ port = … }, callback?)`. "listening" (and the callback) follow; a port
--- in use is an "error".
function Socket:bind(port, callback, third)
    if type(port) == "table" then
        port = port.port
    elseif type(port) == "function" then
        port, callback = nil, port
    elseif type(callback) ~= "function" and callback ~= nil then
        callback = third
    end
    if callback ~= nil then
        validators.validateFunction(callback, "callback")
        self:once("listening", callback)
    end
    if self._closed then errors.raise(notRunning()) end
    if self._port ~= nil then
        errors.raise(errors.new("Error", "ERR_SOCKET_ALREADY_BOUND", "Socket is already bound", 2))
    end
    if port ~= nil and not isPort(port, 0) then errors.raise(badPort(port)) end
    local ok, err = pcall(self._attach, self, port or 0)
    if not ok then
        setImmediate(function() self:emit("error", err) end)
        return self
    end
    self:_announce(true)
    return self
end

--- The computer id `address` names: numbers and broadcast at once, hostnames after a lookup.
function Socket:_resolve(address, fail, ready)
    if address == nil then
        setImmediate(function() ready(net.computerId()) end)
    elseif type(address) == "number" or string.find(address, "^%d+$") then
        local id = tonumber(address)
        if id == nil or id ~= math.floor(id) or id < 0 or id > 9007199254740991 then
            errors.raise(errors.outOfRange("address", "a computer id", address, 3))
        end
        setImmediate(function() ready(id) end)
    elseif address == dgram.BROADCAST then
        if not self._broadcast then
            setImmediate(function() fail(dgramError("EACCES", "send: permission denied (setBroadcast(true) first)")) end)
        else
            setImmediate(function() ready(net.BROADCAST) end)
        end
    else
        require("dns").lookup(address, function(err, found)
            if err ~= nil then fail(err) else ready(tonumber(found)) end
        end)
    end
end

function Socket:_transmit(dst, sport, dport, data, done)
    if self._closed then return done(notRunning()) end
    -- The same rules on every path: the loopback hands other programs a structured clone, so the modems get one too.
    local ok, payload = pcall(clone, data)
    if not ok then return done(payload) end
    local packet = net.makePacket(dst, sport, dport, payload, self._ttl)
    local own = net.computerId()
    if dst == own or dst == net.BROADCAST then net.loopback(packet, self._id) end
    if dst ~= own then
        local result = net.transmit(packet)
        if #result.ids == 0 then
            local failed = result.failed[1]
            return done(failed ~= nil and dgramError("ENOBUFS", "send: " .. failed.id .. ": " .. failed.message)
                or dgramError("ENETUNREACH", "send: no modem"))
        end
    end
    done(nil, sizeOf(data))
end

--- Send a message: `send(msg, port, address?, callback?)`, or for text `send(msg, offset, length, port, address?,
--- callback?)` (`offset` from 1). Without an address it goes to this computer. `callback(err, bytes)`; without one,
--- a failure is an "error" event.
function Socket:send(data, ...)
    local rest = table.pack(...)
    local callback
    if rest.n > 0 and type(rest[rest.n]) == "function" then
        callback = rest[rest.n]
        rest[rest.n] = nil
        rest.n = rest.n - 1
    end
    if type(data) == "string" and rest.n >= 3 and type(rest[1]) == "number" and type(rest[2]) == "number"
        and type(rest[3]) == "number" then
        local offset, length = rest[1], rest[2]
        validators.validateInteger(offset, "offset", 1)
        validators.validateInteger(length, "length", 0)
        data = string.sub(data, offset, offset + length - 1)
        rest = { rest[3], rest[4], n = rest.n - 2 }
    end
    local port, address = rest[1], rest[2]
    if not isPort(port, 1) then errors.raise(badPort(port)) end
    if address ~= nil and type(address) ~= "string" and type(address) ~= "number" then
        errors.raise(errors.invalidArgType("address", { "string", "number" }, address, 2))
    end
    if self._closed then errors.raise(notRunning()) end

    local function done(err, bytes)
        if callback ~= nil then
            callback(err, bytes)
        elseif err ~= nil then
            self:emit("error", err)
        end
    end
    if self._port == nil then
        local ok, err = pcall(self._attach, self, 0)
        if not ok then
            setImmediate(function() done(err) end)
            return
        end
        self:_announce(false)
    end
    local sport = self._port
    self:_resolve(address, done, function(dst) self:_transmit(dst, sport, port, data, done) end)
end

--- `{ address, family, port }` of a bound socket.
function Socket:address()
    if self._port == nil then errors.raise(notRunning()) end
    return { address = tostring(net.computerId()), family = FAMILY, port = self._port }
end

--- Close the socket (its port is free again); "close" (and the callback) follow.
function Socket:close(callback)
    if callback ~= nil then
        validators.validateFunction(callback, "callback")
        self:once("close", callback)
    end
    if self._closed then return self end
    self._closed = true
    self:_release()
    setImmediate(function() self:emit("close") end)
    return self
end

--- Allow sending to `dgram.BROADCAST`.
function Socket:setBroadcast(flag)
    validators.validateBoolean(flag, "flag")
    self._broadcast = flag
end

--- How many repeaters may pass the socket's datagrams on (0: none).
function Socket:setTTL(ttl)
    validators.validateInteger(ttl, "ttl", 0, 255)
    self._ttl = ttl
    return ttl
end

function Socket:ref()
    self._refed = true
    if self._handle ~= nil then loop.handleRef(self._handle, true) end
    return self
end

function Socket:unref()
    self._refed = false
    if self._handle ~= nil then loop.handleRef(self._handle, false) end
    return self
end

function Socket:hasRef()
    return self._refed and self._port ~= nil
end

--- A new socket: `createSocket("udp4")` or `createSocket({ type = "udp4", reuseAddr = true })`, with an optional
--- "message" listener.
function dgram.createSocket(type_, callback)
    local options
    if type(type_) == "string" then
        options = { type = type_ }
    elseif type(type_) == "table" then
        options = type_
    else
        errors.raise(errors.invalidArgType("options", { "string", "table" }, type_, 2))
    end
    if options.type ~= nil and type(options.type) ~= "string" then
        errors.raise(errors.invalidArgValue("options.type", options.type, nil, 2))
    end
    local socket = Socket.new(options)
    if callback ~= nil then
        validators.validateFunction(callback, "callback")
        socket:on("message", callback)
    end
    return socket
end

return dgram
