-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta gps

---Positioning without satellites: `locate` (in `gps/async`) asks the hosts around (computers with a known position
---that run the service `gps-host`) and calculates where this computer is from their distances. It needs at least four
---hosts in range that do not lie in one plane (three can do if the computer is not on the other side of their plane).
---@class GpsModule
---@field GPS_PORT 65534 The port the hosts answer on.
local gps = {}

---@class LocateOptions
---@field timeout? number Seconds to wait for answers (config `gps.timeout`, 2).

return gps
