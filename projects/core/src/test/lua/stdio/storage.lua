-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/storage.ts: values replaced atomically, what a restart between the write and the rename leaves,
-- journals with a limit, the lock between processes, and storage/async. The files are the same as JS's.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local storage = require("storage")
local storageAsync = require("storage/async")
local fs = require("fs")
local json = require("json")
local system = require("system")
local async = require("internal/async")
local child_process = require("child_process")

local function text(file)
    local found, content = pcall(fs.readFileSync, file, "utf8")
    return found and content or nil
end

local function waitClose(child)
    if child.exitCode ~= nil or child.signalCode ~= nil then return child.exitCode end
    return async.await(1, function(callback) child:on("close", callback) end)
end

-- ── names ───────────────────────────────────────────────────────────────────────────────────────────────────────────

eq(storage.DIR, "/var/lib")
eq(storage.open("demo/state").path, "/var/lib/demo/state.json", "a relative name goes under /var/lib")
eq(storage.open("/home/x/../x/state.json").path, "/home/x/state.json", "an absolute path is normalised")
eq(storage.journal("demo/log").path, "/var/lib/demo/log.log")
for _, bad in ipairs({ "", "../etc/x", "a//b", "./a", "a/", "/" }) do
    throws(function() storage.open(bad) end, "ERR_INVALID_ARG_VALUE", "name " .. bad)
end
throws(function() storage.open(1) end, "ERR_INVALID_ARG_TYPE")
throws(function() storage.open("x", { indent = -1 }) end, "ERR_OUT_OF_RANGE")

-- ── values ──────────────────────────────────────────────────────────────────────────────────────────────────────────

do
    local state = storage.open("demo/state")
    eq(state:get(), nil, "nothing stored yet")
    state:set({ n = 1 })
    eq(state:get().n, 1)
    eq(text("/var/lib/demo/state.json"), '{"n":1}\n', "one line of JSON, the directory created")
    eq(fs.existsSync("/var/lib/demo/.state.json.tmp"), false, "the replacement was renamed over the file")
    state:set({ n = 2, tags = { "a" }, none = json.null, empty = json.empty_array })
    local value = state:get()
    eq(value.tags[1], "a")
    ok(rawequal(value.none, json.null), "null survives")
    eq(getmetatable(value.empty), json.array_mt, "an empty array survives")
    throws(function() storage.open("demo/fn"):set(function() end) end, "ERR_INVALID_ARG_VALUE", "not a JSON value")
    throws(function() storage.open("demo/fn"):set(nil) end, "ERR_INVALID_ARG_TYPE")
    state:delete()
    eq(state:get(), nil)
    eq(fs.existsSync("/var/lib/demo/state.json"), false)
    state:delete()

    local pretty = storage.open("/etc/pretty.json", { indent = 2 })
    pretty:set({ a = 1 })
    eq(text("/etc/pretty.json"), '{\n  "a": 1\n}\n', "indented")
end

-- ── a restart between the write and the rename ──────────────────────────────────────────────────────────────────────

do
    local file = "/var/lib/crash/state.json"
    local temp = "/var/lib/crash/.state.json.tmp"
    local state = storage.open("crash/state")
    state:set({ v = 1 })

    fs.writeFileSync(temp, '{"v":2}\n')
    eq(state:get().v, 1, "the old file and a complete replacement: the old value")
    fs.rmSync(file)
    eq(state:get().v, 2, "only the replacement: the new value")
    fs.writeFileSync(temp, '{"v":')
    eq(state:get(), nil, "only a half-written replacement: no value")
    fs.writeFileSync(file, '{"v":1}\n')
    eq(state:get().v, 1, "the old file and a half-written replacement: the old value")
    fs.writeFileSync(file, '{"v":')
    fs.writeFileSync(temp, '{"v":3}\n')
    eq(state:get().v, 3, "a damaged file falls back to a complete replacement")

    fs.rmSync(temp)
    local damaged, err = state:get()
    eq(damaged, nil, "a damaged file with nothing to fall back to: nil and the error")
    eq(err.code, "ERR_STORAGE_INVALID")
    eq(err.path, file)
    eq(err.name, "StorageError")

    fs.writeFileSync(temp, "garbage")
    eq(state:set({ v = 4 }), true, "set gives true")
    eq(text(file), '{"v":4}\n', "the next save replaces a left-over replacement")
    eq(fs.existsSync(temp), false)
    fs.writeFileSync(temp, '{"v":5}\n')
    eq(state:delete(), true, "delete gives true")
    eq(fs.existsSync(temp), false, "delete() removes a left-over replacement too")
end

-- ── update and lock ─────────────────────────────────────────────────────────────────────────────────────────────────

do
    local counter = storage.open("demo/counter")
    local function increment(n) return (n or 0) + 1 end
    eq(counter:update(increment), 1)
    eq(counter:update(increment), 2)
    eq(fs.existsSync("/var/lib/demo/.counter.json.lock"), false, "the lock is released")

    throws(function() counter:update(function() error({ code = "MINE" }) end) end, "MINE")
    throws(function() counter:update(function() error({ code = "ENOENT" }) end) end, "ENOENT",
        "fn's own errors are raised, even one that looks expected")
    eq(counter:get(), 2, "a failing fn changes nothing")
    eq(fs.existsSync("/var/lib/demo/.counter.json.lock"), false, "and releases the lock")
    throws(function() counter:update(1) end, "ERR_INVALID_ARG_TYPE")

    eq(counter:update(function() return nil end), nil, "nil deletes")
    eq(fs.existsSync("/var/lib/demo/counter.json"), false)

    local seen
    local result = storage.lock("demo/counter", function()
        seen = text("/var/lib/demo/.counter.json.lock")
        counter:update(function() return 7 end)
        return "done"
    end)
    eq(result, "done", "lock returns what fn returns")
    eq(json.decode(seen).pid, process.pid, "the lock file names the holder")
    eq(json.decode(seen).startTime, system.process(process.pid).startTime)
    eq(counter:get(), 7, "the holder may take the lock again")

    local lockFile = "/var/lib/demo/.counter.json.lock"
    fs.writeFileSync(lockFile, '{"pid":999,"startTime":1}')
    eq(counter:update(increment), 8, "a lock whose process has ended is free")
    fs.writeFileSync(lockFile, json.encode({ pid = process.pid, startTime = system.process(process.pid).startTime }))
    eq(counter:update(increment), 9, "a lock naming this process that it does not hold is left over")

    fs.writeFileSync("/sleeper.js", "require('system').sleep(100000);")
    local sleeper = child_process.spawn("/sleeper.js")
    local info = system.process(sleeper.pid)
    fs.writeFileSync(lockFile, json.encode({ pid = info.pid, startTime = info.startTime }))
    local none, locked = counter:update(increment, { timeout = 0 })
    eq(none, nil, "a held lock: nil and the error")
    eq(locked.code, "ERR_STORAGE_LOCKED")
    eq(locked.message, "/var/lib/demo/counter.json is locked by process " .. info.pid)
    local ran = false
    local result2, waited = storage.lock("demo/counter", function() ran = true end, { timeout = 100 })
    eq({ result2, waited.code, ran }, { nil, "ERR_STORAGE_LOCKED", false }, "waits, then gives up")
    fs.writeFileSync(lockFile, json.encode({ pid = info.pid, startTime = info.startTime + 1 }))
    eq(counter:update(increment), 10, "the same pid with another start time: a reused pid, abandoned")
    fs.writeFileSync(lockFile, json.encode({ pid = info.pid, startTime = info.startTime }))
    sleeper:kill()
    waitClose(sleeper)
    eq(counter:update(increment), 11, "free once the holder has ended")
    eq(fs.existsSync(lockFile), false)
    throws(function() storage.lock("demo/counter", 1) end, "ERR_INVALID_ARG_TYPE")
end

-- ── journals ────────────────────────────────────────────────────────────────────────────────────────────────────────

do
    local log = storage.journal("/home/test/.history", { limit = 4 })
    eq(log.limit, 4)
    eq(#log:read(), 0, "no file: no entries")
    log:append("a", "b")
    log:append("c")
    eq(table.concat(log:read(), ","), "a,b,c")
    eq(text("/home/test/.history"), "a\nb\nc\n", "one line per entry")
    throws(function() log:append("two\nlines") end, "ERR_INVALID_ARG_VALUE", "a text entry is one line")
    throws(function() log:append(1) end, "ERR_INVALID_ARG_TYPE")
    log:append("d", "e")
    eq(table.concat(log:read(), ","), "b,c,d,e", "read keeps the newest `limit`")
    eq(text("/home/test/.history"), "a\nb\nc\nd\ne\n", "the file may grow 25 % past the limit")
    log:append("f")
    eq(text("/home/test/.history"), "c\nd\ne\nf\n", "then an append cuts it back to the limit")

    log:rewrite({ "1", "2", "3", "4", "5", "6" })
    eq(text("/home/test/.history"), "3\n4\n5\n6\n", "rewrite keeps the newest `limit` too")
    log:rewrite({})
    eq(text("/home/test/.history"), "", "an empty table rewrites to no entries")
    throws(function() log:rewrite("x") end, "ERR_INVALID_ARG_TYPE")

    fs.rmSync("/home/test/.history")
    fs.writeFileSync("/home/test/..history.tmp", "p\nq\n")
    eq(table.concat(log:read(), ","), "p,q", "read falls back to the replacement")
    log:append("r")
    eq(text("/home/test/.history"), "p\nq\nr\n", "an append first puts the replacement in place")

    log:clear()
    eq(fs.existsSync("/home/test/.history"), false)
    eq(#log:read(), 0)

    local moves = storage.journal("demo/moves", { json = true })
    moves:append({ x = 1 }, { x = 2 })
    fs.appendFileSync("/var/lib/demo/moves.log", '{"x":')
    local read = moves:read()
    eq(#read, 2, "a line cut short by a restart is left out")
    eq(read[2].x, 2)
    eq(moves.limit, nil)
    throws(function() storage.journal("x", { limit = -1 }) end, "ERR_OUT_OF_RANGE")
end

-- ── storage/async ───────────────────────────────────────────────────────────────────────────────────────────────────

do
    local state = storageAsync.open("async/state")
    state:set({ n = 1 })
    eq(storage.open("async/state"):get().n, 1, "the same file as storage")
    eq(state:update(function(old) async.sleep(1) return { n = old.n + 1 } end).n, 2, "fn may wait in the task")

    local counter = storageAsync.open("async/counter")
    local tasks = {}
    for i = 1, 10 do
        tasks[i] = async.run(function() counter:update(function(n) return (n or 0) + 1 end) end)
    end
    for i = 1, 10 do async.await(tasks[i]) end
    eq(counter:get(), 10, "updates of tasks of one process wait for each other")

    eq(storageAsync.lock("async/counter", function()
        async.sleep(1)
        eq(select(2, storage.open("async/counter"):update(function(n) return n + 1 end)).code, "ERR_STORAGE_LOCKED",
            "a blocking update cannot wait for the process's own task work")
        eq(select(2, counter:update(function(n) return n + 1 end, { timeout = 100 })).code, "ERR_STORAGE_LOCKED",
            "task work inside lock() waits for the lock itself")
        return "ok"
    end), "ok")
    eq(counter:get(), 10)

    local log = storageAsync.journal("async/log", { limit = 2 })
    eq(log:append("a", "b", "c"), true)
    eq(table.concat(log:read(), ","), "b,c")
end

-- ── two processes, two languages ────────────────────────────────────────────────────────────────────────────────────

do
    fs.writeFileSync("/racer.js", [[
        const storage = require('storage');
        const counter = storage.open('race/counter');
        const log = storage.journal('race/log');
        for (let i = 0; i < 20; i++) {
            counter.update((n) => (n === undefined ? 0 : n) + 1);
            log.append('js ' + i);
        }
    ]])
    local child = child_process.spawn("/racer.js", {}, { stdio = "inherit" })
    local counter = storageAsync.open("race/counter")
    local log = storageAsync.journal("race/log")
    for i = 0, 19 do
        counter:update(function(n) return (n or 0) + 1 end)
        log:append("lua " .. i)
    end
    eq(waitClose(child), 0, "the child ran")
    eq(counter:get(), 40, "no update lost")
    local entries = log:read()
    eq(#entries, 40, "no entry lost")
    eq(fs.existsSync("/var/lib/race/.counter.json.lock"), false)
end
