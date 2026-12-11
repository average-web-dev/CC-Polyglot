-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local function failure(kind, ...)
    local ok, e = pcall(conformance.twice, ...)
    if ok then fail("the call did not fail") end
    if type(e) ~= "table" or e.kind ~= kind then fail("expected " .. kind .. ", got " .. tostring(e)) end
    return tostring(e)
end
local result = conformance.twice(4)
reply({ result = result, type = failure("ARGUMENT_TYPE", "x"), range = failure("ARGUMENT_RANGE", 11) })
