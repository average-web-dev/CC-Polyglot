-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- error.<kind>: an error object with the kind, the code, the native message and the fields.
local kind = args[1]
local ok, e = pcall(conformance.fail, kind)
if ok then fail("the call did not fail") end
if type(e) ~= "table" or e.kind ~= kind or type(tostring(e)) ~= "string" then fail(kind .. " became " .. tostring(e)) end
reply({ code = e.code, message = e.message, detail = e.detail })
