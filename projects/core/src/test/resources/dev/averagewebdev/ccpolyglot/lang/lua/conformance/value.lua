-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- value.*: the value arrives as its Lua rendering and goes back unchanged.
local function keys(t)
    local found = {}
    for k in pairs(t) do found[#found + 1] = tostring(k) end
    table.sort(found)
    return table.concat(found, ",")
end
local checks = {
    absent = function(v) return v == nil end,
    bool = function(v) return v == true end,
    int = function(v) return type(v) == "number" and v == math.floor(v) end,
    float = function(v) return type(v) == "number" and v ~= math.floor(v) end,
    text = function(v) return type(v) == "string" and v == "h\xC3\xA9llo \xE2\x9C\x93 \0 \xF0\x9D\x84\x9E" end,
    bytes = function(v) return v == "\0\1\127\128\255" end,
    list = function(v) return type(v) == "table" and #v == 3 and v[2] == "two" and v[3] == false end,
    map = function(v) return type(v) == "table" and keys(v) == "a,b" end,
    nested = function(v) return type(v) == "table" and type(v.list) == "table" and v.map.deep.deeper.deepest == true end,
}
local kind = args[1]
local data = receive()
if not checks[kind](data) then fail(kind .. " arrived as " .. type(data)) end
reply(data)
