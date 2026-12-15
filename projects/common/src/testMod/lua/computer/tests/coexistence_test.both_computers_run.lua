-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Runs next to a CC: Tweaked computer with the same id (see Coexistence_Test): this file must end up in CC: Polyglot's
-- storage only. In Lua, before CC: Tweaked's computer is turned on, with coroutines and a timer, so that our Cobalt
-- has loaded its classes when CC: Tweaked loads its own (#129).
local timer = require("timer")

local words = {}
local producer = coroutine.wrap(function()
    coroutine.yield("CC:")
    coroutine.yield("Polyglot")
end)
words[#words + 1] = producer()
words[#words + 1] = producer()

timer.after(50, function()
    local file = assert(io.open("/ran.txt", "w"))
    file:write(table.concat(words, " "))
    file:close()
end)
