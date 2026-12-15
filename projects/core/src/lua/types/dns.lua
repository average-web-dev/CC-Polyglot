-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta dns

---Names of computers, after LuaSocket's `socket.dns`: a name is a computer id (`"12"`), `localhost` or this
---computer's hostname, an entry of /etc/hosts, or asked on the network (a broadcast on port 53; `net.timeout`,
---1 second, bounds the wait, during which the process's other tasks run).
---@class DnsModule
---@field async DnsAsyncModule `toip` in a task (`dns/async`).
local dns = {}

---@class LookupOptions
---@field all? boolean Every computer that answers (waits for the whole timeout), not only the first.
---@field timeout? number Seconds to wait for the network.

---What `toip` found besides the first id.
---@class DnsInfo
---@field name string The name asked for.
---@field ids integer[] The ids of the computers with that name (every one that answered, with `options.all`).

---The id of the computer named `name`, and what was found; nil and the error if no computer has the name (ENOTFOUND).
---@param name string
---@param options? LookupOptions
---@return integer|nil id
---@return DnsInfo|table info The info, or the error.
function dns.toip(name, options) end

---This computer's hostname (/etc/hostname, else its label or `computer-<id>`).
---@return string
function dns.gethostname() end

return dns
