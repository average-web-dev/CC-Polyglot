-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local ok, e = pcall(kernel.send, PARENT, function() return 1 end)
if ok then fail("a function was sent") end
if type(e) ~= "table" or e.code ~= "ERR_DATA_CLONE" then fail("refused with " .. tostring(e)) end
reply("refused")
