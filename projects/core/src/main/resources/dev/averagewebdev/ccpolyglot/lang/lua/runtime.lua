-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The runtime of one Lua process (Phase 20): what a script sees before the CraftOS environment (20.2) is built on
-- top. Called once with the host's functions, which stay local to this chunk, as do the built-ins it relies on (a
-- script that patches them changes only its own view).
local host = ...
local write, exit, native = host.write, host.exit, host.native
local select, tostring, type, error, pcall = select, tostring, type, error, pcall
local concat, pack, unpack = table.concat, table.pack, table.unpack
local yield, create, resume, status = coroutine.yield, coroutine.create, coroutine.resume, coroutine.status
local ceil, max, floor = math.ceil, math.max, math.floor
local rep = string.rep

local function joined(...)
    local n = select("#", ...)
    local parts = {}
    for i = 1, n do parts[i] = tostring((select(i, ...))) end
    return concat(parts, "\t")
end

local function expect(index, value, wanted, name)
    local kind = type(value)
    if kind ~= wanted then
        error("bad argument #" .. index .. " to '" .. name .. "' (" .. wanted .. " expected, got " .. kind .. ")", 3)
    end
end

--- Write the arguments to standard output, separated by tabs, with a newline.
function print(...)
    write(1, joined(...) .. "\n")
end

--- Write the arguments to standard error, separated by tabs, with a newline.
function printError(...)
    write(2, joined(...) .. "\n")
end

io = {
    --- Write strings and numbers to standard output.
    write = function(...)
        for i = 1, select("#", ...) do
            local value = select(i, ...)
            local kind = type(value)
            if kind ~= "string" and kind ~= "number" then
                error("bad argument #" .. i .. " to 'write' (string expected, got " .. kind .. ")", 2)
            end
            write(1, tostring(value))
        end
    end,
}

-- ── Events (the core of 20.4) ──────────────────────────────────────────────────────
-- The script runs as a coroutine. Yielding it (os.pullEvent) hands control back to the host until an event it waits
-- for arrives: a native event, a timer ("timer", id), a caught signal ("signal", name). A native call that blocks
-- yields too, so the coroutines of parallel run on meanwhile.

local function pullEventRaw(filter)
    if filter ~= nil then expect(1, filter, "string", "pullEvent") end
    return yield(filter)
end

local function startTimer(seconds)
    expect(1, seconds, "number", "startTimer")
    -- A tick is 50 ms; a timer fires at the earliest on the next one.
    return host.startTimer(max(1, ceil(seconds * 20)))
end

os = {
    --- End the process with an exit code (0 by default).
    exit = function(code)
        if code == true or code == nil then code = 0 elseif code == false then code = 1 end
        exit(code)
    end,
    getpid = function() return host.pid end,
    pullEventRaw = pullEventRaw,
    pullEvent = pullEventRaw,
    --- The names of the computer's native modules, for require.
    nativeModules = function() return host.natives() end,
    --- Queue an event for this process (after those already waiting).
    queueEvent = function(name, ...)
        expect(1, name, "string", "queueEvent")
        host.queue(name, ...)
    end,
    startTimer = startTimer,
    cancelTimer = function(id)
        expect(1, id, "number", "cancelTimer")
        host.cancelTimer(id)
    end,
    sleep = function(seconds)
        local id = startTimer(seconds or 0)
        repeat local _, fired = yield("timer") until fired == id
    end,
    --- Seconds since the epoch (UTC), or of the date in a table.
    time = function(date)
        if date == nil then return floor(host.epoch() / 1000) end
        expect(1, date, "table", "time")
        return host.timeOf(date.year, date.month, date.day, date.hour or 12, date.min or 0, date.sec or 0)
    end,
    --- A date in UTC: computers have no time zone.
    date = function(format, time)
        if format ~= nil then expect(1, format, "string", "date") end
        if time ~= nil then expect(2, time, "number", "date") end
        return host.date(format or "%c", time)
    end,
    --- Seconds of computer time used by the process.
    clock = function() return host.clock() end,
}

-- ── parallel (as in CraftOS) ─────────────────────────────────────────────────────

local function runUntil(limit, ...)
    local count = select("#", ...)
    local routines, filters = {}, {}
    for i = 1, count do
        local fn = select(i, ...)
        expect(i, fn, "function", "parallel")
        routines[i] = create(fn)
    end
    local living = count
    local event = { n = 0 }
    while true do
        for i = 1, count do
            local routine = routines[i]
            if routine and (filters[i] == nil or filters[i] == event[1] or event[1] == "terminate") then
                local ok, filter = resume(routine, unpack(event, 1, event.n))
                if not ok then error(filter, 0) end
                filters[i] = filter
                if status(routine) == "dead" then
                    routines[i] = nil
                    living = living - 1
                    if living <= limit then return i end
                end
            end
        end
        event = pack(yield())
    end
end

parallel = {
    --- Run the functions as coroutines until one of them ends; its index.
    waitForAny = function(...) return runUntil(select("#", ...) - 1, ...) end,
    --- Run the functions as coroutines until all of them end.
    waitForAll = function(...) runUntil(0, ...) end,
}

-- ── Limits ────────────────────────────────────────────────────────────────────────
-- The longest string a process may make. Cobalt has no limit of its own: these are the built-ins that make long
-- strings in one step (a `..` loop is left to the heap guard).

local maxString = host.maxString

string.rep = function(s, n, sep)
    if type(s) == "number" then s = tostring(s) end
    expect(1, s, "string", "rep")
    expect(2, n, "number", "rep")
    if sep ~= nil and type(sep) == "number" then sep = tostring(sep) end
    if n > 0 and #s * n + (sep and #sep * (n - 1) or 0) > maxString then error("string length overflow", 2) end
    return rep(s, n, sep)
end

table.concat = function(list, sep, i, j)
    expect(1, list, "table", "concat")
    sep = sep or ""
    i, j = i or 1, j or #list
    local length = 0
    for k = i, j do
        local item = list[k]
        if type(item) == "string" or type(item) == "number" then length = length + #tostring(item) end
    end
    if j > i then length = length + #sep * (j - i) end
    if length > maxString then error("string length overflow", 2) end
    return concat(list, sep, i, j)
end

-- ── Modules ───────────────────────────────────────────────────────────────────────

local loaded = {}

--- A native module (`internal/fs` & co.) as a table of its functions.
function require(name)
    expect(1, name, "string", "require")
    local module = loaded[name]
    if module == nil then
        module = native(name)
        if module == nil then error("module '" .. name .. "' not found", 2) end
        loaded[name] = module
    end
    return module
end
