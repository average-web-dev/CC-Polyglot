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
    -- xpcall gives the handler the same value: no traceback without the debug library.
    local _, handled = xpcall(f, function(err) return tostring(err) end, ...)
    texts[#texts + 1] = handled
end
attempt(conformance.bug)
attempt(conformance.fail, "STATE")
reply(texts)
