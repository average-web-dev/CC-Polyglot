-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Indices count from 1 in Lua (@Index natives, Q25): the first index is 1, 1 arrives in Java as 0, a map keyed by
-- index has its first entry at 1.
if conformance.firstIndex() ~= 1 then fail("firstIndex is " .. tostring(conformance.firstIndex())) end
if conformance.indexSeen(1) ~= 0 then fail("index 1 arrived as " .. tostring(conformance.indexSeen(1))) end
local indexed = conformance.indexed()
if type(indexed) ~= "table" or indexed[1] ~= "a" then fail("indexed() is " .. tostring(indexed)) end
reply("ok")
