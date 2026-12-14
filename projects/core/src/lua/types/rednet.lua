-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta rednet

---Message-style networking over `dgram` (port 1024), the same messages as JS's rednet (not CC: Tweaked's). Sending,
---receiving and lookups wait for the network: they are in `rednet/async`. A message goes to the first `receive`
---waiting for it, else to the "message" listeners, else into a queue.
---@class RednetModule
local rednet = {}

---@class Message
---@field sender integer The sender's computer id.
---@field message any
---@field protocol string|nil
---@field distance number|nil Blocks between the modems (nil: wired, another dimension or the same computer).

---@class ReceiveOptions
---@field protocol? string Only messages of this protocol.
---@field from? integer Only messages of this computer.
---@field timeout? number Seconds to wait (none: for ever).

---Listen to the messages nobody `receive`s.
---@param event "message"
---@param listener fun(message: Message)
---@return RednetModule
function rednet.on(event, listener) end

---@param event "message"
---@param listener fun(message: Message)
---@return RednetModule
function rednet.off(event, listener) end

---Answer lookups for `protocol` as `name`.
---@param protocol string
---@param name string
function rednet.host(protocol, name) end

---Stop answering for `name` (every name of the protocol without one).
---@param protocol string
---@param name? string
function rednet.unhost(protocol, name) end

return rednet
