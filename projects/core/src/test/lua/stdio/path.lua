-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- path in Lua (20.L, L2): Node's POSIX path functions. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, throws = prelude.eq, prelude.throws
local path = require("path")

eq(path.sep, "/")
eq(path.delimiter, ":")
eq(path.posix, path)

eq(path.normalize(""), ".")
eq(path.normalize("/a//b/../c/."), "/a/c")
eq(path.normalize("a/../../b"), "../b")
eq(path.normalize("/../a"), "/a")
eq(path.normalize("a/b/"), "a/b/")
eq(path.normalize("./"), "./")

eq(path.isAbsolute("/x"), true)
eq(path.isAbsolute("x"), false)

eq(path.join("a", "", "b", "../c"), "a/c")
eq(path.join(), ".")
eq(path.join("/a", "b/"), "/a/b/")

eq(path.resolve("/a", "b", "../c"), "/a/c")
eq(path.resolve("/a", "/b", "c"), "/b/c")
eq(path.resolve("x"), path.join(process.cwd(), "x"))

eq(path.relative("/a/b/c", "/a/d"), "../../d")
eq(path.relative("/a", "/a"), "")

eq(path.dirname("/a/b/"), "/a")
eq(path.dirname("/a"), "/")
eq(path.dirname("a"), ".")
eq(path.dirname(""), ".")
eq(path.dirname("a//b"), "a")

eq(path.basename("/a/b.lua"), "b.lua")
eq(path.basename("/a/b.lua", ".lua"), "b")
eq(path.basename("/a/b/"), "b")
eq(path.basename(".lua", ".lua"), ".lua")

eq(path.extname("a/b.tar.gz"), ".gz")
eq(path.extname(".profile"), "")
eq(path.extname("a."), ".")
eq(path.extname("a"), "")

eq(path.parse("/home/u/file.txt"), { root = "/", dir = "/home/u", base = "file.txt", ext = ".txt", name = "file" })
eq(path.parse("file"), { root = "", dir = "", base = "file", ext = "", name = "file" })
eq(path.format({ dir = "/home/u", base = "file.txt" }), "/home/u/file.txt")
eq(path.format({ root = "/", name = "file", ext = "txt" }), "/file.txt")
eq(path.toNamespacedPath("/a"), "/a")

local err = throws(path.join, "ERR_INVALID_ARG_TYPE", "a", 5)
eq(err.name, "TypeError")
eq(err.message, 'The "path" argument must be of type string. Received type number (5)')
eq(tostring(err), "TypeError: " .. err.message)
throws(path.format, "ERR_INVALID_ARG_TYPE", "x")
