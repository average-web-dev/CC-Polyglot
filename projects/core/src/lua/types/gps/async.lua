-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta gps/async

---`gps` in a task (JS's `gps/promises`).
---@class GpsAsyncModule
---@field GPS_PORT 65534
local gps = {}

---Where this computer is, `{ x, y, z }`, or nil (no or too few hosts answered in time). Lua has no `geometry` yet
---(L6): the point is a plain table.
---@param options? LocateOptions
---@return { x: number, y: number, z: number }|nil
function gps.locate(options) end

return gps
