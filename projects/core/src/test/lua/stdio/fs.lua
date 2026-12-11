-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- fs and fs/async in Lua (20.L, L2): the sync forms, the error-first callbacks, the forms of a task. Run by
-- StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local fsAsync = require("fs/async")
local async = require("internal/async")

eq(fs.constants.F_OK, 0)
eq(fs.R_OK, 4)

-- The sync forms.
fs.mkdirSync("/work/sub", { recursive = true })
fs.writeFileSync("/work/a.txt", "hello")
fs.appendFileSync("/work/a.txt", " world")
eq(fs.readFileSync("/work/a.txt", "utf8"), "hello world")
eq(fs.readFileSync("/work/a.txt", { encoding = "utf8" }), "hello world")
eq(fs.existsSync("/work/a.txt"), true)
eq(fs.existsSync("/work/none"), false)

local stat = fs.statSync("/work/a.txt")
eq(stat.size, 11)
eq(stat:isFile(), true)
eq(stat:isDirectory(), false)
eq(fs.statSync("/work"):isDirectory(), true)
eq(fs.statSync("/work/none", { throwIfNoEntry = false }), nil)

local names = fs.readdirSync("/work")
table.sort(names)
eq(names, { "a.txt", "sub" })
local entries = fs.readdirSync("/work", { withFileTypes = true })
for _, entry in ipairs(entries) do
    eq(entry.parentPath, "/work")
    eq(entry:isDirectory(), entry.name == "sub")
end

fs.copyFileSync("/work/a.txt", "/work/b.txt")
fs.renameSync("/work/b.txt", "/work/sub/c.txt")
eq(fs.readFileSync("/work/sub/c.txt", "utf8"), "hello world")

local err = throws(fs.readFileSync, "ENOENT", "/work/none")
eq(err.path, "/work/none")
eq(err.syscall, "open")
ok(string.find(tostring(err), "ENOENT", 1, true), tostring(err))
throws(fs.readFileSync, "ERR_INVALID_ARG_TYPE", 5)

eq(fs.isReadOnly("/rom"), true)
eq(fs.isReadOnly("/work"), false)
eq(type(fs.getDrive("/work")), "string")

-- The callback forms: later, error first.
local calls = {}
fs.readFile("/work/a.txt", "utf8", function(e, text) calls[#calls + 1] = { "read", e, text } end)
fs.readFile("/work/none", function(e) calls[#calls + 1] = { "missing", e.code } end)
fs.exists("/work/a.txt", function(found) calls[#calls + 1] = { "exists", found } end)
fs.readFile(5, function(e) calls[#calls + 1] = { "bad", e.code } end)
eq(#calls, 0, "callbacks are called later")
throws(fs.readFile, "ERR_INVALID_ARG_TYPE", "/work/a.txt")

-- fs/async: in a task (the main chunk is one), values back or errors raised.
local task = async.run(function()
    eq(fsAsync.readFile("/work/a.txt", "utf8"), "hello world")
    fsAsync.writeFile("/work/d.txt", "async")
    eq(fsAsync.exists("/work/d.txt"), true)
    eq(fsAsync.stat("/work/d.txt").size, 5)
    local failed = throws(fsAsync.readFile, "ENOENT", "/work/none")
    eq(failed.path, "/work/none")
    return "done"
end)
eq(async.await(task), "done")
fsAsync.rm("/work", { recursive = true })
eq(fsAsync.exists("/work"), false)

table.sort(calls, function(a, b) return a[1] < b[1] end)
eq(calls, {
    { "bad", "ERR_INVALID_ARG_TYPE" },
    { "exists", true },
    { "missing", "ENOENT" },
    { "read", nil, "hello world" },
})
