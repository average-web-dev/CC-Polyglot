-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- path in Lua (20.L, L2): POSIX path functions with Penlight's names (L7). Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, throws = prelude.eq, prelude.throws
local path = require("path")

eq(path.sep, "/")
eq(path.dirsep, ":")

eq(path.normpath(""), ".")
eq(path.normpath("/a//b/../c/."), "/a/c")
eq(path.normpath("a/../../b"), "../b")
eq(path.normpath("/../a"), "/a")
eq(path.normpath("a/b/"), "a/b/")
eq(path.normpath("./"), "./")

eq(path.isabs("/x"), true)
eq(path.isabs("x"), false)

eq(path.join("a", "", "b", "../c"), "a/c")
eq(path.join(), ".")
eq(path.join("/a", "b/"), "/a/b/")
eq(path.join("/a", "/b", "c"), "/b/c", "an absolute path starts again, as Penlight's")

eq(path.abspath("../c", "/a/b"), "/a/c")
eq(path.abspath("/b/c", "/a"), "/b/c")
eq(path.abspath("x"), path.join(process.cwd(), "x"))
eq(path.abspath("x", "sub"), path.join(process.cwd(), "sub", "x"), "a relative pwd is from the cwd")

eq(path.relpath("/a/d", "/a/b/c"), "../../d")
eq(path.relpath("/a", "/a"), "")
eq(path.relpath(process.cwd()), "")

eq(path.dirname("/a/b/"), "/a")
eq(path.dirname("/a"), "/")
eq(path.dirname("a"), ".")
eq(path.dirname(""), ".")
eq(path.dirname("a//b"), "a")

eq(path.basename("/a/b.lua"), "b.lua")
eq(path.basename("/a/b/"), "b")

eq(path.extension("a/b.tar.gz"), ".gz")
eq(path.extension(".profile"), "")
eq(path.extension("a."), ".")
eq(path.extension("a"), "")

eq({ path.splitext("/home/u/file.txt") }, { "/home/u/file", ".txt" })
eq({ path.splitext("a/.profile") }, { "a/.profile", "" })
eq({ path.splitpath("/home/u/file.txt") }, { "/home/u", "file.txt" })
eq({ path.splitpath("file") }, { ".", "file" })

local err = throws(path.join, "ERR_INVALID_ARG_TYPE", "a", 5)
eq(err.name, "TypeError")
eq(err.message, 'The "path" argument must be of type string. Received type number (5)')
eq(tostring(err), "TypeError: " .. err.message)
throws(path.abspath, "ERR_INVALID_ARG_TYPE", 5)
