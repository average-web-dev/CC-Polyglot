-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dgram

---Datagram sockets over modems, after LuaSocket's UDP: no events, a socket is read with `receivefrom`, which queues
---what arrives meanwhile. A computer's address is its id (`"3"` or `3`; a hostname works too, see `dns`), a port is
---0–65535. A message is any plain value (string, number, boolean, table), delivered as it was sent, also between JS
---and Lua programs. Waiting happens in the calling task (the process's other tasks go on). The sender's address can
---be forged by anyone on the network.
---@class DgramModule
---@field BROADCAST "broadcast" The address that reaches every computer (needs `setoption("broadcast", true)`).
---@field Socket dgram.Socket The class of sockets.
local dgram = {}

---What else `receivefrom` tells about a datagram.
---@class RemoteInfo
---@field size integer The message's size (a string's length, else its JSON's).
---@field distance number|nil Blocks between the modems; nil for another dimension, a wired modem or the same computer.
---@field broadcast boolean Whether it was sent to every computer.

---A computer id or a hostname.
---@alias Address string|integer

---A datagram socket (`dgram.udp()`).
---@class dgram.Socket
local Socket = {}

---Bind the socket to `port` (0 or nil: a free one) and open the modems' channel. True, or nil and an error
---(`EADDRINUSE` for a port in use, `ENOBUFS` when no modem can open the channel).
---@param port? integer
---@return true|nil
---@return table|nil err
function Socket:setsockname(port) end

---This computer's address and the socket's port, or nil and an error for a socket that is not bound.
---@return string|nil address
---@return integer|table|nil port The port, or the error.
function Socket:getsockname() end

---Send `data` to `port` of `address` (a computer id, a hostname or `dgram.BROADCAST`); an unbound socket is bound to a
---free port first. The message's size, or nil and an error (`ENOTFOUND` for an unknown hostname, `EACCES` for a
---broadcast without the option, `ENETUNREACH` / `ENOBUFS` when no modem sends it).
---@param data any
---@param address Address
---@param port integer
---@return integer|nil size
---@return table|nil err
function Socket:sendto(data, address, port) end

---Wait in the task for the next datagram (one queued since the last call comes at once). `data, address, port, info`,
---or nil and an error (`ETIMEDOUT` after `timeout` seconds, else `settimeout`'s; `ECLOSED` when the socket is closed
---meanwhile). Raises for a socket that was never bound.
---@param timeout? number Seconds.
---@return any data
---@return string|table|nil address The sender's computer id, or the error.
---@return integer|nil port The sender's port.
---@return RemoteInfo|nil info
function Socket:receivefrom(timeout) end

---How long receivefrom waits, in seconds (nil: for ever, the default; 0: not at all).
---@param timeout number|nil
---@return true
function Socket:settimeout(timeout) end

---Set an option: "broadcast" (true allows sending to `dgram.BROADCAST`), "ttl" (how many repeaters may pass the
---datagrams on, 0–255) or "reuseaddr" (before setsockname: several sockets may bind the same port, each gets every
---datagram).
---@param name "broadcast"|"ttl"|"reuseaddr"
---@param value boolean|integer
---@return true
function Socket:setoption(name, value) end

---Close the socket: its port is free again, a waiting receivefrom gives nil and `ECLOSED`.
---@return true
function Socket:close() end

---A new, unbound socket.
---@return dgram.Socket
function dgram.udp() end

return dgram
