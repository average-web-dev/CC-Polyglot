-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CraftOS with HTTP turned off on the server (20.3 D): as in CC, there is no http global, and CC's http programs
-- (wget) say that the http API is not enabled.

local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

eq(nil, http, "the http global")
local errors = {}
local printError = _G.printError
_G.printError = function(text) errors[#errors + 1] = text end
shell.run("/rom/programs/http/wget.lua", "http://127.0.0.1/")
_G.printError = printError
eq("wget requires the http API, but it is not enabled", errors[1], "wget's error")
print("http-disabled ok")
