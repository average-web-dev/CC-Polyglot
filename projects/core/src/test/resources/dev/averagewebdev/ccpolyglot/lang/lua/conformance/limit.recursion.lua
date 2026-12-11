-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local function f() return f() + 1 end
local attempts = {
    recursion = f,
    ["nested source"] = function() assert(load("return " .. string.rep("(", 1e5) .. "1" .. string.rep(")", 1e5))) end,
}
for name, attempt in pairs(attempts) do
    local ok, e = pcall(attempt)
    if ok then fail(name .. " was allowed") end
end
reply("caught")
