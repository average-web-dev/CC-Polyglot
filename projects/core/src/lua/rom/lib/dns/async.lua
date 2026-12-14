-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dns/async` (`dns.async`; JS's `dns/promises`): the lookup in the calling task.

local lookup = require("internal/lookup")

local M = {}

--- `{ address, family }` of the computer with the hostname (with `{ all = true }` a list of them); raises ENOTFOUND.
function M.lookup(hostname, options)
    local normalized = lookup.normalize(options)
    local ids = lookup.resolve(hostname, normalized)
    if normalized.all ~= true then return lookup.result(ids[1]) end
    local all = {}
    for i, id in ipairs(ids) do all[i] = lookup.result(id) end
    return all
end

return M
