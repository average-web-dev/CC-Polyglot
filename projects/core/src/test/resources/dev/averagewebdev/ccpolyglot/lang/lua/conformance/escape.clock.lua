-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local epoch = os.date("*t", 0)
if epoch.year ~= 1970 or epoch.hour ~= 0 then fail("the epoch is " .. os.date("%c", 0)) end
if os.time({ year = 1970, month = 1, day = 1, hour = 0 }) ~= 0 then fail("os.time of the epoch") end
local offset = os.date("%z")
local minutes = tonumber(offset:sub(2, 3)) * 60 + tonumber(offset:sub(4, 5))
reply({ zone = os.date("%Z"), offset = minutes })
