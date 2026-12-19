-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta gps/async

---`gps` in a task (JS's `gps/promises`).
---@class GpsAsyncModule
---@field CHANNEL_GPS 65534
local gps = {}

---Where this computer is, a `geometry` point, or nil (no or too few hosts answered in time).
---@param options? LocateOptions
---@return Point|nil
function gps.locate(options) end

return gps
