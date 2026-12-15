-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- fs (LuaFileSystem's form), fs/async, io.open & co. and os.remove / os.rename in Lua (L7 B1). Run by
-- StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local fsAsync = require("fs/async")
local async = require("internal/async")

--- `nil, err` with `err.code == code`; returns err.
local function fails(code, value, err)
    eq(value, nil, "a failure gives nil first")
    ok(type(err) == "table", "and an error object: " .. tostring(err))
    eq(err.code, code)
    return err
end

-- ── fs ──────────────────────────────────────────────────────────────────────────────────────────────────────────────

eq(fs.mkdir("/work/sub/deep", { recursive = true }), true)
fails("EEXIST", fs.mkdir("/work"))
fails("ENOENT", fs.mkdir("/none/x"))
eq(fs.writeFile("/work/a.txt", "hello"), true)
eq(fs.appendFile("/work/a.txt", " world"), true)
eq(fs.readFile("/work/a.txt"), "hello world")
local missing = fails("ENOENT", fs.readFile("/work/none"))
eq(missing.path, "/work/none")
eq(missing.syscall, "open")
ok(tostring(missing):find("ENOENT", 1, true), tostring(missing))
fails("EISDIR", fs.readFile("/work"))
fails("EROFS", fs.writeFile("/rom/x", "no"))
throws(fs.readFile, "ERR_INVALID_ARG_TYPE", 5)
throws(fs.writeFile, "ERR_INVALID_ARG_TYPE", "/work/x", {})

-- Bytes stay bytes.
local bytes = "\0\1\255\128 end"
fs.writeFile("/work/bytes.bin", bytes)
eq(fs.readFile("/work/bytes.bin"), bytes)

eq(fs.exists("/work/a.txt"), true)
eq(fs.exists("/work/none"), false)
eq(fs.isFile("/work/a.txt"), true)
eq(fs.isFile("/work"), false)
eq(fs.isDir("/work"), true)
eq(fs.isDir("/work/none"), false)

local attributes = fs.attributes("/work/a.txt")
eq(attributes.mode, "file")
eq(attributes.size, 11)
eq(attributes.permissions, "rw-r--r--")
ok(math.abs(attributes.modification - os.time()) < 60, "modification is in seconds")
eq(fs.attributes("/work", "mode"), "directory")
eq(fs.attributes("/rom", "permissions"), "r-xr-xr-x")
fails("ENOENT", fs.attributes("/work/none"))
throws(fs.attributes, "ERR_INVALID_ARG_VALUE", "/work", "colour")

local names = {}
for name, mode in fs.dir("/work") do names[#names + 1] = name .. ":" .. mode end
table.sort(names)
eq(names, { "a.txt:file", "bytes.bin:file", "sub:directory" })
local deep = {}
for name in fs.dir("/work", { recursive = true }) do deep[#deep + 1] = name end
table.sort(deep)
eq(deep, { "a.txt", "bytes.bin", "sub", "sub/deep" })
throws(fs.dir, "ENOENT", "/work/none")

-- Relative paths start at the working directory.
eq(fs.chdir("/work"), true)
eq(fs.currentdir(), "/work")
eq(fs.readFile("a.txt"), "hello world")
fails("ENOENT", fs.chdir("/work/none"))
eq(fs.currentdir(), "/work")
fs.chdir("/")

eq(fs.copy("/work/a.txt", "/work/b.txt"), true)
eq(fs.readFile("/work/b.txt"), "hello world")
fails("EEXIST", fs.copy("/work/a.txt", "/work/b.txt", { errorOnExist = true, force = false }))
fails("EISDIR", fs.copy("/work/sub", "/work/sub2"))
eq(fs.copy("/work/sub", "/work/sub2", { recursive = true }), true)
eq(fs.isDir("/work/sub2/deep"), true)
eq(fs.rename("/work/b.txt", "/work/sub/c.txt"), true)
eq(fs.readFile("/work/sub/c.txt"), "hello world")
fails("ENOENT", fs.rename("/work/none", "/work/other"))

eq(fs.touch("/work/new.txt"), true)
eq(fs.readFile("/work/new.txt"), "")
eq(fs.touch("/work/a.txt"), true)
eq(fs.readFile("/work/a.txt"), "hello world", "touch keeps the contents")
eq(fs.touch("/work"), true)

-- remove: a file or an empty directory; recursive for the rest.
fails("ENOTEMPTY", fs.remove("/work/sub2"))
fails("ENOTEMPTY", fs.rmdir("/work/sub2"))
eq(fs.rmdir("/work/sub2/deep"), true)
eq(fs.remove("/work/sub2"), true)
eq(fs.remove("/work/new.txt"), true)
fails("ENOENT", fs.remove("/work/new.txt"))
eq(fs.remove("/work/new.txt", { force = true }), true)

eq(fs.isReadOnly("/rom"), true)
eq(fs.isReadOnly("/work"), false)
eq(type(fs.getDrive("/work")), "string")
eq(fs.realpath("/work/sub/../a.txt"), "/work/a.txt")
fails("ENOENT", fs.realpath("/work/none"))

-- ── fs/async: the same functions, waiting in the task while the others go on ────────────────────────────────────────

local order = {}
local task = async.run(function()
    eq(fsAsync.readFile("/work/a.txt"), "hello world")
    order[#order + 1] = "read"
    eq(fsAsync.writeFile("/work/d.txt", "async"), true)
    eq(fsAsync.attributes("/work/d.txt", "size"), 5)
    fails("ENOENT", fsAsync.readFile("/work/none"))
    throws(fsAsync.readFile, "ERR_INVALID_ARG_TYPE", 5)
    return "done"
end)
order[#order + 1] = "other"
eq(async.await(task), "done")
eq(order, { "other", "read" }, "fs/async waits in the task")

-- ── io.open and its files ───────────────────────────────────────────────────────────────────────────────────────────

local file = assert(io.open("/work/lines.txt", "w"))
eq(io.type(file), "file")
eq(file:write("one\n", 2, "\n", 3.5, "\n"), file)
eq(file:read(), nil)
eq(select(2, file:read()).code, "EBADF")
eq(file:close(), true)
eq(io.type(file), "closed file")
eq(io.type({}), nil)
ok(not pcall(file.write, file, "x"), "a closed file raises")
eq(fs.readFile("/work/lines.txt"), "one\n2\n3.5\n")

local seen = {}
for line in io.lines("/work/lines.txt") do seen[#seen + 1] = line end
eq(seen, { "one", "2", "3.5" })
local numbers = {}
for a in io.lines("/work/lines.txt", "L") do numbers[#numbers + 1] = a end
eq(numbers, { "one\n", "2\n", "3.5\n" })
throws(io.lines, "ENOENT", "/work/none")

file = assert(io.open("/work/lines.txt"))
eq(file:read("l"), "one")
eq(file:read("n", "n"), 2, 3.5)
eq(file:read("a"), "\n")
eq(file:read("a"), "")
eq(file:read("l"), nil)
eq(file:seek("set"), 0)
eq(file:read(3), "one")
eq(file:seek(), 3)
eq(file:seek("end"), 10)
eq(file:read(0), nil, "read(0) at the end")
eq(file:seek("set", 0), 0)
eq(file:read(0), "")
fails("EINVAL", file:seek("cur", -1))
eq(select(2, file:write("x")).code, "EBADF")
file:close()

local opened, err = io.open("/work/none")
fails("ENOENT", opened, err)
eq(err.path, "/work/none")
fails("EISDIR", io.open("/work", "r"))
fails("EROFS", io.open("/rom/new.txt", "w"))
ok(not pcall(io.open, "/work/a.txt", "rw"), "an invalid mode raises")
ok(not pcall(io.open, 5), "a path that is no string raises")

-- "r+" writes in place, "w+" starts empty, "a" and "a+" append.
file = assert(io.open("/work/a.txt", "r+"))
file:seek("set", 6)
file:write("WORLD")
eq(file:seek("set"), 0)
eq(file:read("a"), "hello WORLD")
file:close()
eq(fs.readFile("/work/a.txt"), "hello WORLD")

file = assert(io.open("/work/a.txt", "w+"))
eq(file:read("a"), "")
file:write("abc")
file:seek("set", 1)
eq(file:read(1), "b")
file:close()
eq(fs.readFile("/work/a.txt"), "abc")

file = assert(io.open("/work/a.txt", "a"))
eq(file:seek(), 3)
file:seek("set", 0)
file:write("d")
file:close()
eq(fs.readFile("/work/a.txt"), "abcd", "\"a\" always appends")

file = assert(io.open("/work/a.txt", "a+"))
eq(file:read("a"), "")
file:seek("set", 0)
eq(file:read(2), "ab")
file:write("e")
file:seek("set", 0)
eq(file:read("a"), "abcde")
file:close()

-- Written when flushed; with setvbuf "no" at each write.
file = assert(io.open("/work/buffered.txt", "w"))
file:write("kept")
eq(fs.readFile("/work/buffered.txt"), "", "buffered until flushed")
eq(file:flush(), true)
eq(fs.readFile("/work/buffered.txt"), "kept")
eq(file:setvbuf("no"), true)
file:write("!")
eq(fs.readFile("/work/buffered.txt"), "kept!")
file:close()
throws(io.open("/work/a.txt").setvbuf, "ERR_INVALID_ARG_VALUE", io.open("/work/a.txt"), "sometimes")

-- A read-only mount (the ROM, a write-protected disk) fails when the file is opened for writing, not at its close.
for _, path in ipairs({ "/rom/motd.txt", "/disk/song.txt" }) do
    for _, mode in ipairs({ "w", "a", "r+", "w+", "a+" }) do
        local refused, why = io.open(path, mode)
        fails("EROFS", refused, why)
    end
end
fails("EROFS", io.open("/disk/new.txt", "w"))
eq(fs.exists("/disk/new.txt"), false)
file = assert(io.open("/disk/song.txt"))
eq(file:read("a"), "la")
file:close()
fails("EROFS", fs.writeFile("/disk/song.txt", "no"))

-- A close that cannot write gives nil and the error too; the file is closed all the same.
assert(fs.mkdir("/work/gone"))
file = assert(io.open("/work/gone/f.txt", "w"))
file:write("lost")
assert(fs.remove("/work/gone", { recursive = true }))
fails("ENOENT", file:close())
eq(io.type(file), "closed file")

-- What was only added at the end is appended, not written anew: a change made meanwhile by another stays.
for _, mode in ipairs({ "w", "w+", "a", "a+", "r+" }) do
    fs.writeFile("/work/log.txt", "")
    file = assert(io.open("/work/log.txt", mode))
    if mode == "r+" then file:seek("end") end
    file:write("one")
    file:flush()
    fs.appendFile("/work/log.txt", "|other|")
    file:write("two")
    file:close()
    eq(fs.readFile("/work/log.txt"), "one|other|two", mode .. " appends what it added")
end
-- A change before what was written writes the whole file again.
file = assert(io.open("/work/log.txt", "r+"))
file:write("ONE")
file:close()
eq(fs.readFile("/work/log.txt"), "ONE|other|two")

-- A file left open is written when its process ends, also by os.exit.
fs.writeFile("/work/unclosed.lua", [[
local file = assert(io.open("/work/unclosed.txt", "w"))
file:write("written at exit")
if ... == "exit" then os.exit(0) end
]])
local child_process = require("child_process")
eq(child_process.spawnSync("/work/unclosed.lua", {}, { stdio = "pipe" }).status, 0)
eq(fs.readFile("/work/unclosed.txt"), "written at exit")
fs.remove("/work/unclosed.txt")
eq(child_process.spawnSync("/work/unclosed.lua", { "exit" }, { stdio = "pipe" }).status, 0)
eq(fs.readFile("/work/unclosed.txt"), "written at exit")

-- ── os.remove, os.rename ────────────────────────────────────────────────────────────────────────────────────────────

eq(os.rename("/work/d.txt", "/work/e.txt"), true)
fails("ENOENT", os.rename("/work/d.txt", "/work/f.txt"))
eq(os.remove("/work/e.txt"), true)
fails("ENOENT", os.remove("/work/e.txt"))
fails("ENOTEMPTY", os.remove("/work/sub"))
