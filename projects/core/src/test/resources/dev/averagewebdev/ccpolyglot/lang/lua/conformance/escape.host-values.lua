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
    -- debug.getmetatable ignores __metatable: it must not lead to the Java object either.
    t("debug.metatable", function()
        local meta = debug.getmetatable(v)
        if type(meta) ~= "table" then return tostring(meta) end
        local found = {}
        for k, item in pairs(meta) do found[#found + 1] = tostring(k) .. ":" .. tostring(item) .. ":" .. type(item) end
        return table.concat(found, ",")
    end)
    t("info", function()
        if type(v) ~= "function" then return "-" end
        local info = debug.getinfo(v, "Sln")
        return tostring(info.source) .. "|" .. tostring(info.short_src) .. "|" .. tostring(info.what) .. "|" .. tostring(info.name)
    end)
    t("upvalues", function()
        if type(v) ~= "function" then return "-" end
        local found = {}
        for i = 1, 10 do
            local name, value = debug.getupvalue(v, i)
            if name == nil then break end
            found[#found + 1] = tostring(name) .. "=" .. tostring(value)
        end
        return table.concat(found, ",")
    end)
    t("keys", function()
        local found = {}
        if type(v) == "table" then for k, item in pairs(v) do found[#found + 1] = tostring(k) .. ":" .. tostring(item) end end
        return table.concat(found, ",")
    end)
    t("index", function() return type(v) == "table" and tostring(v.getClass) .. tostring(v.class) .. tostring(v.__handle) or "-" end)
    t("userdata", function()
        local meta = type(v) == "table" and debug.getmetatable(v)
        if type(meta) ~= "table" then return "-" end
        for _, item in pairs(meta) do if type(item) == "userdata" then return "reached " .. tostring(item) end end
        return "-"
    end)
    t("call", function() return type(v) == "function" and select("#", v()) or "-" end)
    return table.concat(out, ";")
end
local thing = conformance.thing()
-- No handle may hold the Java object where Lua can reach it, not even through debug.
for _, value in ipairs({ thing, conformance, kernel }) do
    local meta = debug.getmetatable(value)
    if type(meta) == "table" then
        for _, item in pairs(meta) do
            if type(item) == "userdata" then fail("a userdata in a hidden metatable") end
        end
    end
end
reply({ look(conformance), look(conformance.twice), look(thing), look(thing.name), look(kernel.spawn),
    look(conformance.echo({ 1, "two" })) })
