-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dgram

---Node's datagram sockets over modems: a computer's address is its id (`"3"` or `3`; a hostname works too, see
---`dns`), a port is 0–65535. A message is any plain value (string, number, boolean, table), delivered as it was sent,
---also between JS and Lua programs. A bound socket keeps the program alive until it is closed or `unref()`ed. The
---sender's address can be forged by anyone on the network.
---@class DgramModule
---@field BROADCAST "broadcast" The address that reaches every computer (needs `setBroadcast(true)`).
---@field Socket dgram.Socket The class.
local dgram = {}

---Where a datagram came from.
---@class RemoteInfo
---@field address string The sender's computer id.
---@field family string `"computer"`.
---@field port integer The sender's port.
---@field size integer The message's size (a string's length, else its JSON's).
---@field distance number|nil Blocks between the modems; nil for another dimension, a wired modem or the same computer.
---@field broadcast boolean Whether it was sent to every computer.

---@class SocketOptions
---@field type? string `"udp4"` (any type is the same here).
---@field reuseAddr? boolean Several sockets may bind the same port (each gets every datagram).

---A computer id or a hostname.
---@alias Address string|integer

---A datagram socket, an `events.EventEmitter` with the events "message" `(message, rinfo)`, "listening", "close" and
---"error" `(err)`.
---@class dgram.Socket: events.EventEmitter
local Socket = {}

---A new socket (`createSocket` is the usual way).
---@param options? SocketOptions
---@return dgram.Socket
function Socket.new(options) end

---Add a listener ("message": `fn(message, rinfo)`).
---@param event string
---@param listener fun(...: any)
---@return dgram.Socket self
function Socket:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return dgram.Socket self
function Socket:once(event, listener) end

---Bind the socket to a port (0 or nil: a free one); "listening" (and the callback) follow, a port in use is an
---"error". Also `bind(port, address, callback?)` and `bind({ port = … }, callback?)`.
---@param port? integer|{ port?: integer }
---@param callback? fun()
---@return dgram.Socket self
function Socket:bind(port, callback) end

---Send a message: `send(msg, port, address?, callback?)`, or for text `send(msg, offset, length, port, address?,
---callback?)` (`offset` from 1). Without an address it goes to this computer; an unbound socket binds a free port.
---`callback(err, bytes)`; without one, a failure is an "error" event.
---@param message any
---@param port integer
---@param address? Address|fun(err: table|nil, bytes: integer|nil)
---@param callback? fun(err: table|nil, bytes: integer|nil)
function Socket:send(message, port, address, callback) end

---The bound address.
---@return { address: string, family: string, port: integer }
function Socket:address() end

---Close the socket; its port is free again, "close" (and the callback) follow.
---@param callback? fun()
---@return dgram.Socket self
function Socket:close(callback) end

---Allow sending to `dgram.BROADCAST`.
---@param flag boolean
function Socket:setBroadcast(flag) end

---How many repeaters may pass the socket's datagrams on (0–255, default 8; 0: only modems in range).
---@param ttl integer
---@return integer
function Socket:setTTL(ttl) end

---Keep the program alive while the socket is bound (the default).
---@return dgram.Socket self
function Socket:ref() end

---Do not keep the program alive for this socket.
---@return dgram.Socket self
function Socket:unref() end

---Whether the socket keeps the program alive.
---@return boolean
function Socket:hasRef() end

---A new socket: `createSocket("udp4")` or `createSocket({ type = "udp4", reuseAddr = true })`, with an optional
---"message" listener.
---@param type string|SocketOptions
---@param callback? fun(message: any, rinfo: RemoteInfo)
---@return dgram.Socket
function dgram.createSocket(type, callback) end

return dgram
