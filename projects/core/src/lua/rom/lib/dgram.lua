-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dgram`: datagram sockets over modems in Lua's form (L7 M3, after LuaSocket's UDP): no events, a socket is read
--- with `receivefrom`, which queues what arrives meanwhile. The wire format is JS's, so JS and Lua programs and
--- computers talk to each other. A computer's address is its id (`"3"` or `3`; a hostname works too, see `dns`), a
--- port is 0–65535 and has nothing to do with the modem channels.
---
--- ```lua
--- local udp = dgram.udp()
--- assert(udp:setsockname(5000))
--- udp:sendto("hello", "3", 5000)
--- local data, address, port = udp:receivefrom(10)
--- udp:close()
--- ```
---
--- Waiting (`receivefrom`, and `sendto` to a hostname) happens in the calling task: datagrams arrive through the
--- process's loop, so its other tasks go on meanwhile. A failure a program must expect gives nil and an error; a
--- misuse raises. Trust: the sender's address can be forged by anyone on the network.

local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local timers = require("internal/timer")
local net = require("internal/net")
local socket = require("internal/dgram_socket")

local dgram = {}

--- The address that reaches every computer (needs `setoption("broadcast", true)` on the sending socket).
dgram.BROADCAST = socket.BROADCAST
-- How many received datagrams a socket keeps until they are read; the oldest goes first, as with UDP.
local QUEUE_LIMIT = 256

local function failure(code, message)
    return errors.new("Error", code, message .. " (" .. code .. ")", 1)
end

local Socket = {}
Socket.__index = Socket
dgram.Socket = Socket

--- A new, unbound socket.
function dgram.udp()
    local self = setmetatable({
        _socket = socket.Socket.new(), _queue = {}, _waiters = {}, _timeout = nil, _closed = false,
    }, Socket)
    -- The socket keeps the program alive only while a receivefrom waits.
    self._socket:unref()
    self._socket:on("message", function(data, rinfo) self:_receive(data, rinfo) end)
    -- A send's failure reaches its sendto; nothing else is reported as an event.
    self._socket:on("error", function() end)
    return self
end

function Socket:_receive(data, rinfo)
    local datagram = { data, rinfo.address, rinfo.port,
        { size = rinfo.size, distance = rinfo.distance, broadcast = rinfo.broadcast } }
    local waiter = table.remove(self._waiters, 1)
    if waiter ~= nil then
        waiter(datagram)
        return
    end
    if #self._queue >= QUEUE_LIMIT then table.remove(self._queue, 1) end
    self._queue[#self._queue + 1] = datagram
end

function Socket:_refresh()
    if #self._waiters > 0 then self._socket:ref() else self._socket:unref() end
end

function Socket:_checkOpen(level)
    if self._closed then
        errors.raise(errors.new("Error", "ERR_SOCKET_DGRAM_NOT_RUNNING", "Not running", level + 1))
    end
end

--- Bind the socket to `port` (0 or nil: a free one) and open the modems' channel: true, or nil and an error
--- (`EADDRINUSE` for a port in use, `ENOBUFS` when no modem can open the channel).
function Socket:setsockname(port)
    self:_checkOpen(2)
    if port == nil then port = 0 end
    if type(port) ~= "number" or port ~= math.floor(port) or port < 0 or port > net.MAX_PORT then
        errors.raise(errors.new("RangeError", "ERR_SOCKET_BAD_PORT",
            "Port should be >= 0 and < 65536. Received " .. tostring(port) .. ".", 2))
    end
    if self._socket._port ~= nil then
        errors.raise(errors.new("Error", "ERR_SOCKET_ALREADY_BOUND", "Socket is already bound", 2))
    end
    local ok, err = pcall(self._socket._attach, self._socket, port)
    if not ok then return nil, err end
    local opened = net.openChannel()
    if #opened.ids == 0 and #opened.failed > 0 then
        self._socket:_release()
        local failed = opened.failed[1]
        return nil, failure("ENOBUFS", "bind: " .. failed.id .. ": " .. failed.message)
    end
    return true
end

--- This computer's address and the socket's port, or nil and an error for a socket that is not bound.
function Socket:getsockname()
    local port = self._socket._port
    if port == nil then
        return nil, errors.new("Error", "ERR_SOCKET_DGRAM_NOT_RUNNING", "Not running", 1)
    end
    return tostring(net.computerId()), port
end

--- Send `data` (a string, number, boolean or table, delivered as it was sent) to `port` of `address` (a computer id,
--- a hostname or `dgram.BROADCAST`). An unbound socket is bound to a free port first. The message's size, or nil and
--- an error (`ENOTFOUND` for an unknown hostname, `EACCES` for a broadcast without the option, `ENETUNREACH` /
--- `ENOBUFS` when no modem sends it).
function Socket:sendto(data, address, port)
    self:_checkOpen(2)
    if address == nil then
        errors.raise(errors.invalidArgType("address", { "string", "number" }, address, 2))
    end
    local inner = self._socket
    -- The checks of the arguments raise here, in the caller's task.
    if inner._port == nil then
        local ok, err = pcall(inner._attach, inner, 0)
        if not ok then return nil, err end
        inner:_announce(false)
    end
    local err, bytes = async.await(1, function(settle) inner:send(data, port, address, settle) end)
    if err ~= nil then return nil, err end
    return bytes
end

--- Wait for the next datagram (one queued since the last call comes at once): `data, address, port, info` (`info`:
--- `size`, `distance`, nil for another dimension, a wired modem or the same computer, and `broadcast`), or nil and an
--- error (`ETIMEDOUT` after `timeout` seconds, else `settimeout`'s; `ECLOSED` when the socket is closed meanwhile).
function Socket:receivefrom(timeout)
    if timeout ~= nil then validators.validateNumber(timeout, "timeout") else timeout = self._timeout end
    local queued = table.remove(self._queue, 1)
    if queued ~= nil then return queued[1], queued[2], queued[3], queued[4] end
    if self._closed then return nil, failure("ECLOSED", "receivefrom: the socket is closed") end
    if self._socket._port == nil then
        errors.raise(errors.new("Error", "ERR_SOCKET_DGRAM_NOT_RUNNING", "Not running: setsockname first", 2))
    end
    if timeout ~= nil and timeout <= 0 then return nil, failure("ETIMEDOUT", "receivefrom: timed out") end
    local datagram, err = async.await(1, function(settle)
        local timer
        local function waiter(result, reason)
            if timer ~= nil then timer:cancel() end
            for i, other in ipairs(self._waiters) do
                if other == waiter then table.remove(self._waiters, i) break end
            end
            self:_refresh()
            settle(result, reason)
        end
        if timeout ~= nil then
            timer = timers.after(timeout * 1000, function()
                waiter(nil, failure("ETIMEDOUT", "receivefrom: timed out"))
            end)
        end
        self._waiters[#self._waiters + 1] = waiter
        self:_refresh()
        return { close = function()
            if timer ~= nil then timer:cancel() end
            for i, other in ipairs(self._waiters) do
                if other == waiter then table.remove(self._waiters, i) break end
            end
            self:_refresh()
        end }
    end)
    if datagram == nil then return nil, err end
    return datagram[1], datagram[2], datagram[3], datagram[4]
end

--- How long receivefrom waits, in seconds (nil: for ever, the default; 0: not at all).
function Socket:settimeout(timeout)
    if timeout ~= nil then validators.validateNumber(timeout, "timeout") end
    self._timeout = timeout
    return true
end

local OPTIONS = {
    broadcast = function(inner, value)
        validators.validateBoolean(value, "value")
        inner:setBroadcast(value)
    end,
    ttl = function(inner, value)
        validators.validateInteger(value, "value", 0, 255)
        inner:setTTL(value)
    end,
    reuseaddr = function(inner, value)
        validators.validateBoolean(value, "value")
        if inner._port ~= nil then
            errors.raise(errors.new("Error", "ERR_SOCKET_ALREADY_BOUND", "reuseaddr is set before setsockname", 4))
        end
        inner._reuseAddr = value
    end,
}

--- Set an option: "broadcast" (true allows sending to dgram.BROADCAST), "ttl" (how many repeaters may pass the
--- datagrams on, 0–255) or "reuseaddr" (before setsockname: several sockets may bind the same port, each gets every
--- datagram). True.
function Socket:setoption(name, value)
    self:_checkOpen(2)
    validators.validateOneOf(name, "name", { "broadcast", "ttl", "reuseaddr" })
    OPTIONS[name](self._socket, value)
    return true
end

--- Close the socket: its port is free again, a waiting receivefrom gives nil and `ECLOSED`. True.
function Socket:close()
    if self._closed then return true end
    self._closed = true
    self._socket:close()
    local waiters = self._waiters
    self._waiters = {}
    for _, waiter in ipairs(waiters) do waiter(nil, failure("ECLOSED", "receivefrom: the socket is closed")) end
    return true
end

return dgram
