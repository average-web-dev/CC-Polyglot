-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

print("ready")
local keep = {}
while true do
    keep[#keep + 1] = string.rep("x", 8000) .. #keep
    if #keep > 10000 then keep = {} end
end
