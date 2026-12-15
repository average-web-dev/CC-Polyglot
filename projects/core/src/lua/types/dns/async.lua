-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dns/async

---`dns` in a task (JS's `dns/promises`).
---@class DnsAsyncModule
local dns = {}

---The id of the computer named `name`, as `dns.toip`, waiting in the task.
---@param name string
---@param options? LookupOptions
---@return integer|nil id
---@return DnsInfo|table info The info, or the error.
function dns.toip(name, options) end

---This computer's hostname, as `dns.gethostname`.
---@return string
function dns.gethostname() end

return dns
