-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local max = tonumber(args[1])
local attempts = {
    rep = function() return string.rep("x", max + 1) end,
    ["rep with a separator"] = function() return string.rep("x", max / 2 + 1, "y") end,
    concat = function() local s = string.rep("x", max / 2 + 1) return table.concat({ s, s }) end,
}
for name, attempt in pairs(attempts) do
    local ok, e = pcall(attempt)
    if ok then fail(name .. ": a longer string was allowed") end
    if not tostring(e):find("string length overflow", 1, true) then fail(name .. " failed with " .. tostring(e)) end
end
reply("caught")
