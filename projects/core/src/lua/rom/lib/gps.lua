-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `gps`: positioning without satellites (gps.ts in Lua). `locate()` (in `gps/async`) asks the hosts around
--- (computers with a known position that run the service `gps-host`) and returns where this computer is from their
--- distances, or nil. It needs at least four hosts in range that do not lie in one plane (three can do if the computer
--- is not on the other side of their plane).

return {
    CHANNEL_GPS = require("internal/gps").CHANNEL_GPS,
}
