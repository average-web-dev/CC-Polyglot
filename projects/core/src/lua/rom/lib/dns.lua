-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dns`: names of computers, after LuaSocket's `socket.dns` (dns.ts in Lua). `toip(name)` finds a computer's id: a
--- name is a computer id (`"12"`), `localhost` or this computer's hostname, an entry of /etc/hosts, or asked on the
--- network (a broadcast on port 53; `net.timeout`, 1 second, bounds the wait, during which the process's other tasks
--- run). `dns.async` (`dns/async`) is the same in a task.
---
---   local id, err = dns.toip("lab-door")      -- 12, or nil and ENOTFOUND

local lookup = require("internal/lookup")
local hostname = require("internal/hostname")

local dns = {}

--- The id of the computer named `name` and `{ name, ids }` (every computer that answered, with `options.all`), or nil
--- and the error (ENOTFOUND).
dns.toip = lookup.toip

--- This computer's hostname (/etc/hostname, else the label or `computer-<id>`).
dns.gethostname = hostname.hostname

dns.async = require("dns/async")

return dns
