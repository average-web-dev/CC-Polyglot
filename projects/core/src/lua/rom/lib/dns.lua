-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dns`: Node's `dns` for a network of computers (dns.ts in Lua): `lookup(hostname)` finds a computer's id. A name is
--- a computer id (`"12"`), `localhost` or this computer's hostname, an entry of /etc/hosts, or asked on the network
--- (a broadcast on port 53; `net.timeout`, 1 second, bounds the wait). `dns.async` (`dns/async`) waits in a task.
---
---   dns.lookup("lab-door", function(err, address) … end)     -- address: "12"

local lookup = require("internal/lookup")
local async = require("internal/async")
local validators = require("internal/validators")

local dns = {}

--- `lookup(hostname, options?, callback)`: `callback(err, address, family)`, or with `{ all = true }`
--- `callback(err, { { address, family } … })`. The callback runs later, as a task of its own.
function dns.lookup(hostname, options, callback)
    if callback == nil then options, callback = nil, options end
    validators.validateFunction(callback, "callback")
    validators.validateString(hostname, "hostname")
    local normalized = lookup.normalize(options)
    async.run(function()
        local ok, ids = pcall(lookup.resolve, hostname, normalized)
        if not ok then return callback(ids) end
        if normalized.all == true then
            local all = {}
            for i, id in ipairs(ids) do all[i] = lookup.result(id) end
            callback(nil, all)
        else
            callback(nil, lookup.result(ids[1]).address, 0)
        end
    end)
end

--- The ids of the computers that have the hostname (waits in the calling task; the first one, unless `options.all`).
dns.resolve = lookup.resolve

dns.async = require("dns/async")

return dns
