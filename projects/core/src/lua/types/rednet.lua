-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta rednet

---Message-style networking over modems in CC: Tweaked's wire format (CraftOS computers and JS programs understand it),
---in CC's form. Sending, receiving and lookups wait for the network in the calling task. A message goes to the first
---`receive` waiting for it, else to the "message" listeners, else into a queue.
---@class RednetModule
---@field CHANNEL_BROADCAST 65535 The channel of messages to every computer (and the recipient of a broadcast).
---@field CHANNEL_REPEAT 65533 The channel repeaters listen on; every message is copied there.
---@field MAX_ID_CHANNELS 65500 How many channels are reserved for computer ids: a computer listens on its id modulo this.
local rednet = {}

---What a "message" listener gets: the sender's id, the message, its protocol and the distance.
---@alias RednetListener fun(sender: integer, message: any, protocol: string|nil, distance: number|nil)

---Listen to the messages nobody `receive`s.
---@param event "message"
---@param listener RednetListener
---@return RednetModule
function rednet.on(event, listener) end

---@param event "message"
---@param listener RednetListener
---@return RednetModule
function rednet.off(event, listener) end

---Send a message to a computer (id or hostname), waiting in the task; whether it went out (not whether it arrived).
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

---The next message that matches `protocol` and `from`, from the queue or as it arrives, as CC's: the sender's id, the
---message, its protocol and the distance (nil: wired, another dimension or the same computer); nil after `timeout`
---seconds (none: it waits for ever). `receive(timeout)` works too.
---@param protocol? string|number
---@param timeout? number
---@param from? integer
---@return integer|nil sender
---@return any message
---@return string|nil protocol
---@return number|nil distance
function rednet.receive(protocol, timeout, from) end

---With a `name`: the first computer that hosts `protocol` as that name (nil if none answers); without: the ids of all
---hosts of the protocol as several results, sorted, as CC's (waits for the whole timeout, config `net.timeout`).
---@param protocol string
---@param name? string
---@param options? { timeout?: number }
---@return integer|nil ...
function rednet.lookup(protocol, name, options) end

---Answer lookups for `protocol` as `name`.
---@param protocol string
---@param name string
function rednet.host(protocol, name) end

---Stop answering for `name` (every name of the protocol without one).
---@param protocol string
---@param name? string
function rednet.unhost(protocol, name) end

return rednet
