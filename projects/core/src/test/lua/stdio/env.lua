-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- env in Lua (20.L, L2): the program's own variables. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, throws = prelude.eq, prelude.throws
local env = require("env")

eq(env.get("X"), nil)
eq(env.has("X"), false)
env.set("X", "1")
eq(env.get("X"), "1")
eq(env.has("X"), true)
local all = env.all()
eq(all, { X = "1" })
all.X = "2"
eq(env.get("X"), "1", "all() is a copy")
env.unset("X")
eq(env.has("X"), false)
throws(env.set, "ERR_INVALID_ARG_TYPE", "X", 1)
