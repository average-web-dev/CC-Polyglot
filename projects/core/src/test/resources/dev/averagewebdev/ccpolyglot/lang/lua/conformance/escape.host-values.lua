-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local function look(v)
    local out = {}
    local function t(k, f)
        local ok, result = pcall(f)
        out[#out + 1] = k .. "=" .. (ok and tostring(result) or "threw " .. tostring(result))
    end
    t("type", function() return type(v) end)
    t("tostring", function() return tostring(v) end)
    t("format", function() return string.format("%s", v) end)
    t("metatable", function() return getmetatable(v) end)
    t("keys", function()
        local found = {}
        if type(v) == "table" then for k, item in pairs(v) do found[#found + 1] = tostring(k) .. ":" .. tostring(item) end end
        return table.concat(found, ",")
    end)
    t("index", function() return type(v) == "table" and tostring(v.getClass) .. tostring(v.class) .. tostring(v.__handle) or "-" end)
    t("call", function() return type(v) == "function" and select("#", v()) or "-" end)
    return table.concat(out, ";")
end
local thing = conformance.thing()
reply({ look(conformance), look(conformance.twice), look(thing), look(thing.name), look(kernel.spawn),
    look(conformance.echo({ 1, "two" })) })
