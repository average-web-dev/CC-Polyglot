-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `dns/async` (`dns.async`; JS's `dns/promises`): `toip` in the calling task.

local lookup = require("internal/lookup")
local hostname = require("internal/hostname")

return {
    toip = lookup.toip,
    gethostname = hostname.hostname,
}
