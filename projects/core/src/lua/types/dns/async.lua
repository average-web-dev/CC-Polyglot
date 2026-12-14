-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dns/async

---`dns` in a task (JS's `dns/promises`).
---@class DnsAsyncModule
local dns = {}

---The computer with the hostname; with `{ all = true }` a list of them. An unknown name raises ENOTFOUND.
---@param hostname string
---@param options? LookupOptions|integer
---@return LookupAddress|LookupAddress[]
function dns.lookup(hostname, options) end

return dns
