-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dns

---Node's `dns` for a network of computers: a hostname is a computer id (`"12"`), `localhost` or this computer's
---hostname, an entry of /etc/hosts, or asked on the network (a broadcast on port 53; `net.timeout`, 1 second, bounds
---the wait).
---@class DnsModule
---@field async DnsAsyncModule The lookup in a task (`dns/async`).
local dns = {}

---@class LookupAddress
---@field address string The computer id.
---@field family 0

---@class LookupOptions
---@field all? boolean Every computer that answers (waits for the whole timeout), not only the first.
---@field timeout? number Seconds to wait for the network.

---Find a computer's id: `callback(err, address, family)`, or with `{ all = true }` `callback(err, { LookupAddress… })`.
---The callback runs later, as a task of its own; an unknown name is the error ENOTFOUND.
---@param hostname string
---@param options LookupOptions|integer|nil|fun(err: table|nil, address: string|nil, family: integer|nil)
---@param callback? fun(err: table|nil, address: string|LookupAddress[]|nil, family: integer|nil)
function dns.lookup(hostname, options, callback) end

---The ids of the computers that have the hostname (waits in the calling task; the first one, unless `options.all`).
---@param hostname string
---@param options? LookupOptions
---@return integer[]
function dns.resolve(hostname, options) end

return dns
