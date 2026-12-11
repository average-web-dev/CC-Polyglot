-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local ok, e = pcall(conformance.bug)
if ok then fail("the call did not fail") end
local parts = { tostring(e) }
for k, v in pairs(e) do parts[#parts + 1] = tostring(k) .. "=" .. tostring(v) end
parts[#parts + 1] = tostring(getmetatable(e))
reply({ message = e.message, text = table.concat(parts, "\n") })
