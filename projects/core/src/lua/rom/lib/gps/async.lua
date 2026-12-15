-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `gps/async` (JS's `gps/promises`): `locate` in the calling task.

local gps = require("internal/gps")
local validators = require("internal/validators")
local errors = require("internal/errors")

local M = { GPS_PORT = gps.GPS_PORT }

--- Where this computer is, a `geometry` point, or nil (no or too few hosts answered within `options.timeout` seconds,
--- config `gps.timeout`, 2).
function M.locate(options)
    if options == nil then options = {} end
    validators.validateTable(options, "options")
    if options.timeout ~= nil then
        validators.validateNumber(options.timeout, "options.timeout")
        if options.timeout < 0 then errors.raise(errors.outOfRange("options.timeout", ">= 0", options.timeout, 2)) end
    end
    return gps.locate(options.timeout).point
end

return M
