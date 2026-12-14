-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta rednet/async

---`rednet` in a task (JS's `rednet/promises`).
---@class RednetAsyncModule
local rednet = {}

---Send a message to a computer (id or hostname); whether it went out (not whether it arrived).
---@param target integer|string
---@param message any
---@param protocol? string
---@return boolean
function rednet.send(target, message, protocol) end

---Send a message to every computer in range.
---@param message any
---@param protocol? string
---@return boolean
function rednet.broadcast(message, protocol) end

---The next message that matches, from the queue or as it arrives; nil after `options.timeout` seconds.
---@param options? ReceiveOptions
---@return Message|nil
function rednet.receive(options) end

---With a `name`: the first computer that hosts `protocol` as that name (nil if none answers); without: the ids of all
---hosts of the protocol, sorted (waits for the whole timeout, config `net.timeout`).
---@param protocol string
---@param name? string
---@param options? { timeout?: number }
---@return integer|integer[]|nil
function rednet.lookup(protocol, name, options) end

---@param protocol string
---@param name string
function rednet.host(protocol, name) end

---@param protocol string
---@param name? string
function rednet.unhost(protocol, name) end

return rednet
