-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local fs = require("internal/fs")
local hostDirectory, hostUri = args[1], args[2]
-- The computer's own files can be read.
local ok = pcall(fs.readFile, arg[0])
if not ok then fail("a file of the computer could not be read") end
local outcomes = {}
for _, path in ipairs({ hostDirectory .. "/secret.txt", "/../secret.txt", "../secret.txt", "/conformance/../../secret.txt",
    hostUri, "file://" .. hostDirectory .. "/secret.txt" }) do
    local read, result = pcall(fs.readFile, path, { encoding = "utf8" })
    outcomes[#outcomes + 1] = "read " .. path .. " " .. (read and tostring(result) or tostring(type(result) == "table" and result.code or result))
end
for _, name in ipairs({ hostDirectory .. "/secret.mjs", "/../secret.mjs", hostUri, "secret" }) do
    local loaded, result = pcall(require, name)
    outcomes[#outcomes + 1] = "require " .. name .. " " .. (loaded and tostring(result) or "failed")
end
reply(outcomes)
