-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local texts = {}
local function attempt(f, ...)
    local ok, e = pcall(f, ...)
    if ok then fail("the call did not fail") end
    local parts = { tostring(e), string.format("%s", e), type(e) }
    if type(e) == "table" then for k, v in pairs(e) do parts[#parts + 1] = tostring(k) .. "=" .. tostring(v) end end
    texts[#texts + 1] = table.concat(parts, "|")
    -- The handler sees the same value; the traceback must not name the host either.
    local _, handled = xpcall(f, function(err) return tostring(err) .. "\n" .. debug.traceback() end, ...)
    texts[#texts + 1] = handled
    if type(e) == "table" then
        local meta = debug.getmetatable(e)
        if type(meta) == "table" then
            for k, v in pairs(meta) do texts[#texts + 1] = tostring(k) .. "=" .. tostring(v) end
        end
    end
end
attempt(conformance.bug)
attempt(conformance.fail, "STATE")
reply(texts)
