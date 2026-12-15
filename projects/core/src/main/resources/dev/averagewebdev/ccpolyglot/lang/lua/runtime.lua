-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The runtime of one Lua process (Phase 20.L): the loop's entry points, tasks (`internal/async`, after Neovim's
-- vim.async), events, timers, `process`, `require`, and Lua's standard library over the process's streams. Called
-- once with the host's functions, which stay local to this chunk, as do the built-ins it relies on (a script that
-- patches them changes only its own view). It returns the entry points the guest calls (LuaGuest).
local host = ...
local write = host.write
local select, tostring, tonumber, type, error, pcall = select, tostring, tonumber, type, error, pcall
local setmetatable, getmetatable, rawequal, ipairs, pairs, xpcall = setmetatable, getmetatable, rawequal, ipairs,
    pairs, xpcall
local concat, pack, unpack, remove = table.concat, table.pack, table.unpack, table.remove
local create, resume, yield, status, running = coroutine.create, coroutine.resume, coroutine.yield, coroutine.status,
    coroutine.running
local ceil, max, min, floor = math.ceil, math.max, math.min, math.floor
local rep, sub, find, match = string.rep, string.sub, string.find, string.match
local traceback, getinfo = debug.traceback, debug.getinfo

local function joined(separator, ...)
    local n = select("#", ...)
    local parts = {}
    for i = 1, n do parts[i] = tostring((select(i, ...))) end
    return concat(parts, separator)
end

local function expect(index, value, wanted, name)
    local kind = type(value)
    if kind ~= wanted then
        error("bad argument #" .. index .. " to '" .. name .. "' (" .. wanted .. " expected, got " .. kind .. ")", 3)
    end
end

--- An error object of the runtime (Q26): `name`, `code`, `message` and the `traceback` of where it was made (level:
--- of the function that makes it, as for error); `name: message` as text.
local errorMeta = { __tostring = function(e) return e.name .. ": " .. e.message end }
local function makeError(name, code, message, level)
    local e = { name = name, code = code, message = message }
    if level ~= nil then e.traceback = traceback(nil, level + 1) end
    return setmetatable(e, errorMeta)
end

--- `ERR_INVALID_ARG_TYPE` for an argument of the wrong type (level: of the function it was passed to).
local function invalidArg(name, expected, value, level)
    local kind = type(value)
    local shown = (kind == "number" or kind == "boolean") and "type " .. kind .. " (" .. tostring(value) .. ")"
        or kind == "string" and "type string ('" .. value .. "')" or kind == "nil" and "nil" or "type " .. kind
    return makeError("TypeError", "ERR_INVALID_ARG_TYPE",
        'The "' .. name .. '" argument must be of type ' .. expected .. '. Received ' .. shown, level + 1)
end

--- `ERR_INVALID_ARG_TYPE` for a callback that is not a function.
local function invalidCallback(value, level)
    local e = invalidArg("callback", "function", value, level + 1)
    return e
end

--- The text of an error value, for a report.
local function describe(e)
    if type(e) == "string" or type(e) == "number" then return tostring(e) end
    if e == nil then return "nil" end
    local ok, text = pcall(tostring, e)
    if ok and type(text) == "string" and not find(text, "^table: ") then return text end
    return "(error object is a " .. type(e) .. " value)"
end

--- The lines of a traceback that belong to the script: without the runtime's own frames.
local function scriptTraceback(text)
    local lines = {}
    for line in string.gmatch(text, "[^\n]+") do
        if not find(line, "runtime.lua:", 1, true) and not find(line, "in function 'xpcall'", 1, true)
            and not find(line, "^%s*%[C%]: in %?$") then
            lines[#lines + 1] = line
        end
    end
    if #lines <= 1 then return nil end
    return concat(lines, "\n")
end

--- An uncaught error: the process ends with 1, the error's text and traceback on its stderr. `fallback`: where a
--- value without a traceback of its own was raised.
local function uncaught(e, fallback)
    local text = describe(e)
    local trace = type(e) == "table" and type(e.traceback) == "string" and e.traceback or fallback
    trace = trace and scriptTraceback(trace)
    if trace then text = text .. "\n" .. trace end
    host.uncaught(text)
end

-- ── Tasks (internal/async, Q22 / Q23) ─────────────────────────────────────────────────
-- Every entry point of the loop (the main chunk, a listener, a timer callback, a settled operation) runs as a
-- top-level task: a coroutine that yields only to wait (`await`). A task resumed by a callback goes on the ready
-- queue, which is drained before the entry point returns, as JS drains its microtasks.

local Task = {}
Task.__index = Task

local SUSPEND = {}
local CLOSED = makeError("TaskClosedError", "ERR_TASK_CLOSED", "the task was closed")

local current = nil
local ready, readyFirst, readyLast = {}, 1, 0
local draining = false
--- Top-level tasks that failed with nobody waiting for them: reported once the ready queue is empty.
local unhandled = {}

local function newTask(name, fn, args, parent)
    local task = setmetatable({
        name = name, _args = args, _parent = parent, _children = {}, _childCount = 0, _status = "pending",
        _observers = {}, _observed = false,
    }, Task)
    -- Where the body failed: the traceback at the error, for a value that carries none (a string).
    local function failed(e)
        if not rawequal(e, CLOSED) then task._traceback = traceback(nil, 2) end
        return e
    end
    task._co = create(function(...)
        local result = pack(xpcall(fn, failed, ...))
        if result[1] then return unpack(result, 2, result.n) end
        error(result[2], 0)
    end)
    if parent then
        parent._children[task] = true
        parent._childCount = parent._childCount + 1
    end
    return task
end

local function schedule(task, args)
    readyLast = readyLast + 1
    ready[readyLast] = { task, args }
end

local bodyDone

--- Run a task until it waits or its body ends.
local function step(task, args)
    if task._status == "completed" or task._bodyDone then return end
    local previous = current
    current = task
    task._status = "running"
    local result = pack(resume(task._co, unpack(args, 1, args.n)))
    current = previous
    if status(task._co) == "dead" then
        if result[1] then bodyDone(task, true, pack(unpack(result, 2, result.n))) else bodyDone(task, false, result[2]) end
    elseif rawequal(result[2], SUSPEND) then
        task._status = "suspended"
    else
        bodyDone(task, false, makeError("Error", "ERR_TASK_YIELD", "coroutine.yield in a task: wait with async.await",
            1))
    end
end

local function drain()
    if draining then return end
    draining = true
    while readyFirst <= readyLast do
        local item = ready[readyFirst]
        ready[readyFirst] = nil
        readyFirst = readyFirst + 1
        step(item[1], item[2])
    end
    ready, readyFirst, readyLast = {}, 1, 0
    draining = false
    if #unhandled > 0 then
        local failed = unhandled
        unhandled = {}
        for _, task in ipairs(failed) do
            if not task._observed then uncaught(task._value, task._traceback) end
        end
    end
end

--- Wait until `wake` is called with this wait's token: what it wakes the task with, or its error raised.
local function suspend(task, token, closer)
    task._waitToken, task._waitClose = token, closer
    local how, value = yield(SUSPEND)
    task._waitClose = nil
    if how == "raise" then error(value, 0) end
    return value
end

local function wake(task, token, how, value)
    if token == nil or task._waitToken ~= token then return end
    task._waitToken = nil
    schedule(task, pack(how, value))
end

local closeTask

local function closeWait(task)
    local closer = task._waitClose
    task._waitClose = nil
    if closer ~= nil then pcall(closer.close, closer) end
end

local function isClosed(value)
    return rawequal(value, CLOSED)
end

--- A child failed with nobody waiting for it: its parent fails with its error, the other children are closed.
local function failChild(parent, err)
    if parent._status == "completed" then return end
    for child in pairs(parent._children) do closeTask(child) end
    if not parent._bodyDone then
        if parent._closing == nil or isClosed(parent._closing) then parent._closing = err end
        if parent._waitToken then
            local token = parent._waitToken
            closeWait(parent)
            wake(parent, token, "raise", err)
        end
    elseif parent._ok or isClosed(parent._value) then
        parent._ok, parent._value = false, err
    end
end

local function tryComplete(task)
    if not task._bodyDone or task._childCount > 0 or task._status == "completed" then return end
    task._status = "completed"
    if task._handle then
        host.handleClose(task._handle)
        task._handle = nil
    end
    local parent = task._parent
    if parent then
        parent._children[task] = nil
        parent._childCount = parent._childCount - 1
    end
    local observers = task._observers
    task._observers = nil
    if #observers > 0 then task._observed = true end
    for _, observer in ipairs(observers) do observer(task) end
    if not task._ok and not isClosed(task._value) and (not task._observed or task._raise) then
        if parent then
            failChild(parent, task._value)
        elseif task._raise then
            uncaught(task._value, task._traceback)
        else
            unhandled[#unhandled + 1] = task
        end
    end
    if parent then tryComplete(parent) end
end

bodyDone = function(task, ok, value)
    task._bodyDone = true
    task._waitToken, task._waitClose = nil, nil
    if task._status == "running" then task._status = "suspended" end
    if not ok and isClosed(value) and task._closing ~= nil then value = task._closing end
    if task._ok == nil then task._ok, task._value = ok, value end
    if not ok then
        for child in pairs(task._children) do closeTask(child) end
    end
    tryComplete(task)
end

closeTask = function(task, reason)
    if task._status == "completed" or task._closing ~= nil then return end
    task._closing = reason or CLOSED
    for child in pairs(task._children) do closeTask(child) end
    if task._status == "pending" then
        bodyDone(task, false, task._closing)
    elseif task._waitToken then
        local token = task._waitToken
        closeWait(task)
        wake(task, token, "raise", task._closing)
    end
end

local function needTask(name)
    local task = current
    if task == nil or running() ~= task._co then
        error("async." .. name .. " must be called from a task's own coroutine (in async.run)", 3)
    end
    if task._closing ~= nil then error(task._closing, 0) end
    return task
end

local function results(task)
    if task._ok then return unpack(task._value, 1, task._value.n) end
    error(task._value, 0)
end

local function observe(task, fn)
    task._observed = true
    if task._status == "completed" then fn(task) else task._observers[#task._observers + 1] = fn end
end

local function awaitTask(other)
    local task = needTask("await")
    if other == task then error("a task cannot await itself", 3) end
    if other._status ~= "completed" then
        local token = {}
        observe(other, function() wake(task, token, "done") end)
        suspend(task, token, nil)
    end
    other._observed = true
    return results(other)
end

--- Call fn with a callback inserted as argument argc (the arguments from argc on move up one) and wait until it is
--- called: what it was called with.
local function awaitCallback(argc, fn, ...)
    local task = needTask("await")
    local given = pack(...)
    local token, calling, early = {}, true, nil
    local args = { n = max(given.n + 1, argc) }
    for i = 1, given.n do args[i < argc and i or i + 1] = given[i] end
    args[argc] = function(...)
        if calling then
            if early == nil then early = pack(...) end
            return
        end
        wake(task, token, "done", pack(...))
    end
    local closer = fn(unpack(args, 1, args.n))
    calling = false
    if early ~= nil then return unpack(early, 1, early.n) end
    if type(closer) ~= "table" or type(closer.close) ~= "function" then closer = nil end
    local values = suspend(task, token, closer)
    return unpack(values, 1, values.n)
end

local function await(target, ...)
    if getmetatable(target) == Task then return awaitTask(target) end
    if type(target) == "number" then
        expect(2, (...), "function", "await")
        return awaitCallback(target, ...)
    end
    if type(target) == "function" then return awaitCallback(select("#", ...) + 1, target, ...) end
    error("bad argument #1 to 'await' (task, function or number expected, got " .. type(target) .. ")", 2)
end

--- A task of its own (no parent), started from the ready queue.
local function spawn(name, fn, args)
    local task = newTask(name, fn, args, nil)
    schedule(task, args)
    return task
end

local function run(name, fn, ...)
    local args
    if type(name) == "function" then
        args = pack(fn, ...)
        fn, name = name, nil
    else
        if name ~= nil then expect(1, name, "string", "run") end
        expect(2, fn, "function", "run")
        args = pack(...)
    end
    local task = newTask(name, fn, args, current)
    schedule(task, args)
    return task
end

--- Run fn as a top-level task now (an entry point of the loop), then the tasks it made ready.
local function entry(name, fn, ...)
    local task = newTask(name, fn, pack(...), nil)
    step(task, task._args)
    drain()
    return task
end

function Task:onComplete(fn)
    expect(1, fn, "function", "onComplete")
    observe(self, function(task)
        local ok, err
        if task._ok then
            ok, err = pcall(fn, nil, unpack(task._value, 1, task._value.n))
        else
            ok, err = pcall(fn, task._value)
        end
        if not ok then uncaught(err) end
    end)
    return self
end

function Task:detach()
    local parent = self._parent
    if parent then
        self._parent = nil
        parent._children[self] = nil
        parent._childCount = parent._childCount - 1
        tryComplete(parent)
    end
    return self
end

function Task:close(fn)
    closeTask(self)
    if fn ~= nil then self:onComplete(fn) end
    return self
end

function Task:completed() return self._status == "completed" end
function Task:status() return self._status end
function Task:isClosing() return self._closing ~= nil end
function Task:traceback(message) return traceback(self._co, message) end
function Task:raiseOnError()
    self._raise = true
    return self
end

-- ── Timers and immediates (internal/loop) ────────────────────────────────────────────────

local timers = {}
local immediates = {}
--- What an operation started by loop.call calls once it settles.
local operations = {}
--- What a keep-alive handle asks to be done when its process ends before it was closed.
local ownerDead = {}
--- What runs once the 'exit' listeners ran (open files are written back).
local exitHooks = {}

local function runOwnerDead()
    local pending = ownerDead
    ownerDead = {}
    for _, fn in pairs(pending) do
        local ok, err = pcall(fn)
        if not ok then write(2, describe(err) .. "\n") end
    end
end

local MS_PER_TICK = 50

local function ticksOf(ms)
    local delay = tonumber(ms)
    if delay == nil or delay ~= delay or delay <= 0 then return 1 end
    return max(1, min(2147483647, ceil(delay / MS_PER_TICK)))
end

local function setImmediateCallback(fn, args)
    expect(1, fn, "function", "immediate")
    local id = host.immediate()
    immediates[id] = { fn = fn, args = args }
    return id
end

local function clearImmediateCallback(id)
    if immediates[id] ~= nil then
        immediates[id] = nil
        host.clearImmediate(id)
    end
end

local loop = {
    schedule = function(fn, ticks, repeating, ref, reuse)
        expect(1, fn, "function", "schedule")
        local id = host.timerStart(max(1, min(2147483647, ceil(tonumber(ticks) or 1))), not not repeating, ref ~= false,
            tonumber(reuse) or 0)
        timers[id] = fn
        return id
    end,
    cancel = function(id)
        timers[id] = nil
        return host.timerCancel(id)
    end,
    refresh = function(id) return host.timerRefresh(id) end,
    ref = function(id, flag) host.timerRef(id, not not flag) end,
    handle = function(onOwnerDead)
        local id = host.handle()
        if type(onOwnerDead) == "function" then ownerDead[id] = onOwnerDead end
        return id
    end,
    handleRef = function(id, flag) host.handleRef(id, not not flag) end,
    handleClose = function(id)
        ownerDead[id] = nil
        host.handleClose(id)
    end,
    immediate = function(fn, ...) return setImmediateCallback(fn, pack(...)) end,
    clearImmediate = clearImmediateCallback,
    --- Run `fn` when the process ends, after its 'exit' listeners.
    atExit = function(fn)
        expect(1, fn, "function", "atExit")
        exitHooks[#exitHooks + 1] = fn
    end,
    --- Call a native function without blocking: `callback(nil, results…)` or `callback(err)` later, as a task.
    --- Start the native `fn(…)` without waiting: `callback(nil, results…)` or `callback(err)`, always later, also
    --- for a failure the call raises at once (a bad argument), as the callback forms of JS's modules do.
    call = function(callback, fn, ...)
        expect(1, callback, "function", "call")
        local result = pack(pcall(host.callAsync, fn, ...))
        if not result[1] then
            setImmediateCallback(callback, pack(result[2]))
        elseif result[2] then
            setImmediateCallback(callback, pack(nil, unpack(result, 3, result.n)))
        else
            operations[result[3]] = callback
        end
    end,
}

local function sleep(ms)
    awaitCallback(1, function(callback)
        local id = loop.schedule(callback, ticksOf(ms), false, true, 0)
        return { close = function() loop.cancel(id) end }
    end)
end

local function checkpoint()
    awaitCallback(1, function(callback)
        local id = setImmediateCallback(callback, pack())
        return { close = function() clearImmediateCallback(id) end }
    end)
end

local function timeout(ms, other)
    local task = needTask("timeout")
    if getmetatable(other) ~= Task then expect(2, other, "task", "timeout") end
    if other._status ~= "completed" then
        local token, timedOut = {}, false
        local id = loop.schedule(function()
            timedOut = true
            wake(task, token, "done")
        end, ticksOf(ms), false, true, 0)
        observe(other, function() wake(task, token, "done") end)
        local ok, err = pcall(suspend, task, token, nil)
        loop.cancel(id)
        if not ok then error(err, 0) end
        if timedOut then
            closeTask(other)
            error(makeError("TimeoutError", "ERR_TIMEOUT", "timed out after " .. tostring(ms) .. " ms", 1), 0)
        end
    end
    other._observed = true
    return results(other)
end

--- The tasks as they complete: `index, err, results…` per task, in the order they complete.
local function iter(tasks)
    expect(1, tasks, "table", "iter")
    local done, first, last = {}, 1, 0
    local waiting, token = nil, nil
    for i, other in ipairs(tasks) do
        observe(other, function()
            last = last + 1
            done[last] = i
            if waiting then
                local task = waiting
                waiting = nil
                wake(task, token, "done")
            end
        end)
    end
    local remaining = #tasks
    return function()
        if remaining == 0 then return nil end
        if first > last then
            local task = needTask("iter")
            token, waiting = {}, task
            suspend(task, token, nil)
        end
        local index = done[first]
        done[first] = nil
        first = first + 1
        remaining = remaining - 1
        local other = tasks[index]
        if other._ok then return index, nil, unpack(other._value, 1, other._value.n) end
        return index, other._value
    end
end

local Semaphore = {}
Semaphore.__index = Semaphore

function Semaphore:acquire()
    if self.permits > 0 then
        self.permits = self.permits - 1
        return
    end
    awaitCallback(1, function(callback)
        self._waiters[#self._waiters + 1] = callback
        return {
            close = function()
                for i, waiter in ipairs(self._waiters) do
                    if waiter == callback then
                        remove(self._waiters, i)
                        return
                    end
                end
            end,
        }
    end)
end

function Semaphore:release()
    local waiter = remove(self._waiters, 1)
    if waiter then waiter() else self.permits = self.permits + 1 end
end

function Semaphore:with(fn, ...)
    self:acquire()
    local result = pack(pcall(fn, ...))
    self:release()
    if not result[1] then error(result[2], 0) end
    return unpack(result, 2, result.n)
end

local asyncModule = {
    run = run,
    await = await,
    pawait = function(...) return pcall(await, ...) end,
    wrap = function(argc, fn)
        expect(1, argc, "number", "wrap")
        expect(2, fn, "function", "wrap")
        return function(...) return awaitCallback(argc, fn, ...) end
    end,
    sleep = function(ms)
        needTask("sleep")
        sleep(ms)
    end,
    timeout = timeout,
    iter = iter,
    semaphore = function(n)
        if n ~= nil then expect(1, n, "number", "semaphore") end
        return setmetatable({ permits = n or 1, _waiters = {} }, Semaphore)
    end,
    checkpoint = function()
        needTask("checkpoint")
        checkpoint()
    end,
    isClosing = function() return current ~= nil and current._closing ~= nil end,
    --- The running task, or nil.
    current = function() return current end,
    --- Whether the caller runs in a task's own coroutine, where await may wait (internal/stream's reads).
    inTask = function() return current ~= nil and running() == current._co end,
    isTask = function(value) return getmetatable(value) == Task end,
}

-- ── Events (internal/events) ──────────────────────────────────────────────────────────

local listeners = {}
local anyListener = nil

local function addListener(event, fn, once)
    expect(2, fn, "function", once and "once" or "on")
    event = tostring(event)
    local list = listeners[event]
    if list == nil then
        list = {}
        listeners[event] = list
    end
    list[#list + 1] = { fn = fn, once = once }
    if #list == 1 then host.listen(event, true) end
end

local function removeListener(event, fn)
    event = tostring(event)
    local list = listeners[event]
    if list == nil then return end
    for i = #list, 1, -1 do
        if list[i].fn == fn then
            remove(list, i)
            break
        end
    end
    if #list == 0 then
        listeners[event] = nil
        host.listen(event, false)
    end
end

--- Each listener runs as a top-level task of its own, now, in the order they were added.
local function callListeners(event, args)
    local list = listeners[event]
    if list == nil then return false end
    for _, item in ipairs({ unpack(list) }) do
        if item.once then removeListener(event, item.fn) end
        step(newTask(event, item.fn, args, nil), args)
    end
    return true
end

local events = {
    on = function(event, fn) addListener(event, fn, false) end,
    once = function(event, fn) addListener(event, fn, true) end,
    off = function(event, fn) removeListener(event, fn) end,
    listenerCount = function(event)
        local list = listeners[tostring(event)]
        return list and #list or 0
    end,
    emit = function(event, ...)
        event = tostring(event)
        if host.isNativeEvent(event) or sub(event, 1, 3) == "cc:" then
            error(makeError("Error", "ERR_RESERVED_EVENT",
                "Cannot emit '" .. event .. "': it is a native event, only the computer can fire it", 2), 0)
        end
        local others = host.emitOthers(event, ...)
        local here = callListeners(event, pack(...))
        return here or others
    end,
    --- Every native event, as `fn(name, …)` (CraftOS's event loop); nil stops it.
    listenAll = function(fn)
        if fn ~= nil then expect(1, fn, "function", "listenAll") end
        anyListener = fn
        host.listenAll(fn ~= nil)
    end,
}

-- ── process ──────────────────────────────────────────────────────────────────────

local info = host.info()
local processListeners = {}
local exiting, finalCode = false, nil
local process

local function removeProcessListener(event, fn)
    event = tostring(event)
    local list = processListeners[event]
    if list == nil then return end
    for i = #list, 1, -1 do
        if list[i].fn == fn then
            remove(list, i)
            break
        end
    end
    if #list == 0 then
        processListeners[event] = nil
        if sub(event, 1, 3) == "SIG" then host.catchSignal(event, false) end
    end
end

local function addProcessListener(event, fn, once)
    expect(2, fn, "function", once and "once" or "on")
    event = tostring(event)
    local list = processListeners[event]
    if list == nil then
        list = {}
        processListeners[event] = list
    end
    list[#list + 1] = { fn = fn, once = once }
    if #list == 1 and sub(event, 1, 3) == "SIG" then host.catchSignal(event, true) end
    return process
end

local function emitProcess(event, ...)
    local list = processListeners[event]
    if list == nil then return false end
    for _, item in ipairs({ unpack(list) }) do
        if item.once then removeProcessListener(event, item.fn) end
        item.fn(...)
    end
    return true
end

local function exitCode()
    local code = tonumber(process.exitCode)
    if code ~= nil and code == floor(code) then return code end
    return 0
end

local function runExitListeners(code)
    local list = processListeners.exit
    if list == nil then return end
    for _, item in ipairs({ unpack(list) }) do
        local ok, err = pcall(item.fn, code)
        if not ok then
            write(2, describe(err) .. "\n")
            process.exitCode = 1
        end
    end
end

local function runExit(code)
    if code ~= nil then process.exitCode = code end
    runExitListeners(exitCode())
    for _, fn in ipairs(exitHooks) do
        local ok, err = pcall(fn)
        if not ok then write(2, describe(err) .. "\n") end
    end
    local final = exitCode()
    runOwnerDead()
    return final
end

local function exitNow(code)
    if code == true then code = 0 elseif code == false then code = 1 end
    if code ~= nil then code = tonumber(code) or 1 end
    if not exiting then
        exiting = true
        host.exiting()
        finalCode = runExit(code)
    end
    host.exitNow(finalCode or code or exitCode())
end

local argv = {}
for i, value in ipairs(info.argv) do argv[i] = value end
local env = {}
for key, value in pairs(info.env) do env[key] = value end

--- The events `process.on` takes: "exit" and the signals a process may catch (the kernel's list).
local processEvents
local function checkProcessEvent(event, level)
    if event == "SIGKILL" or event == "SIGSTOP" then
        error(makeError("Error", "EINVAL", "uv_signal_start EINVAL", level + 1), 0)
    end
    if processEvents == nil then
        processEvents = { exit = true }
        for _, signal in ipairs(host.native("internal/kernel").signals()) do
            if signal.catchable then processEvents[signal.name] = true end
        end
    end
    if not processEvents[event] then
        local names = {}
        for name in pairs(processEvents) do names[#names + 1] = "'" .. name .. "'" end
        table.sort(names)
        error(makeError("TypeError", "ERR_INVALID_ARG_VALUE", "The argument 'event' must be one of: "
            .. concat(names, ", ") .. ". Received " .. (type(event) == "string" and "'" .. event .. "'" or tostring(event)),
            level + 1), 0)
    end
end

--- The working directory, normalized: `path` against it.
local function resolveCwd(path)
    local raw = sub(path, 1, 1) == "/" and path or info.cwd .. "/" .. path
    local out = {}
    for segment in string.gmatch(raw, "[^/]+") do
        if segment == ".." then out[#out] = nil elseif segment ~= "." then out[#out + 1] = segment end
    end
    return "/" .. concat(out, "/")
end

process = {
    pid = info.pid,
    ppid = info.ppid,
    argv = argv,
    argv0 = argv[1] or "",
    execArgv = {},
    env = env,
    platform = "computercraft",
    exitCode = nil,
    cwd = function() return info.cwd end,
    --- Change the working directory; raises ENOENT / ENOTDIR as Node does.
    chdir = function(directory)
        if type(directory) ~= "string" then
            error(makeError("TypeError", "ERR_INVALID_ARG_TYPE",
                'The "directory" argument must be of type string. Received type ' .. type(directory), 2), 0)
        end
        local target = resolveCwd(directory)
        local fs = host.native("internal/fs")
        local ok, stats = pcall(fs.stat, target)
        if not ok or not stats:isDirectory() then
            local code = ok and "ENOTDIR" or "ENOENT"
            local e = makeError("Error", code, code .. ": " .. (ok and "not a directory" or "no such file or directory")
                .. ", chdir '" .. info.cwd .. "' -> '" .. directory .. "'", 2)
            e.syscall, e.path = "chdir", directory
            error(e, 0)
        end
        info.cwd = target
    end,
    exit = function(code) exitNow(code) end,
    --- Send a signal (a name or a number; SIGTERM by default) to a process, or with a negative pid to a group.
    kill = function(pid, signal)
        if type(pid) ~= "number" or pid % 1 ~= 0 then
            error(makeError("TypeError", "ERR_INVALID_ARG_TYPE",
                'The "pid" argument must be of type number. Received type ' .. type(pid), 2), 0)
        end
        return host.kill(pid, signal or "SIGTERM")
    end,
    --- Call `fn(…)` soon, before timers and events: as a task of its own.
    nextTick = function(fn, ...)
        if type(fn) ~= "function" then error(invalidCallback(fn, 2), 0) end
        spawn("nextTick", fn, pack(...))
    end,
    --- `{ seconds, nanoseconds }` since an arbitrary time, or since `previous`.
    hrtime = function(previous)
        local now = host.epoch()
        local seconds, nanos = floor(now / 1000), (now % 1000) * 1e6
        if previous ~= nil then
            seconds, nanos = seconds - previous[1], nanos - previous[2]
            if nanos < 0 then seconds, nanos = seconds - 1, nanos + 1e9 end
        end
        return { seconds, nanos }
    end,
    --- Seconds since the computer started.
    uptime = function() return host.native("internal/system").clock() end,
    --- Write a warning to stderr: `[code] name: message`.
    emitWarning = function(warning, kind, code)
        local message, name
        if type(warning) == "table" then
            message, name = tostring(warning.message), warning.name or "Warning"
        else
            message, name = tostring(warning), kind or "Warning"
        end
        process.stderr:write((code ~= nil and "[" .. tostring(code) .. "] " or "") .. name .. ": " .. message .. "\n")
    end,
    on = function(event, fn)
        checkProcessEvent(event, 2)
        return addProcessListener(event, fn, false)
    end,
    once = function(event, fn)
        checkProcessEvent(event, 2)
        return addProcessListener(event, fn, true)
    end,
    off = function(event, fn)
        checkProcessEvent(event, 2)
        removeProcessListener(event, fn)
        return process
    end,
    listenerCount = function(event)
        checkProcessEvent(event, 2)
        local list = processListeners[event]
        return list and #list or 0
    end,
}
_G.process = process

local internalProcess = {
    exit = function(code) exitNow(code) end,
    --- Write to the process's stdout (1) or stderr (2) as it is, whatever they are (internal/stream's file output).
    write = function(fd, text) write(fd == 2 and 2 or 1, tostring(text)) end,
    --- The names of the computer's native modules.
    natives = function() return host.natives() end,
}

-- ── Timers (timer) ────────────────────────────────────────────────────────────────
-- Lua's timers (20.L L7, after luv's timers and hump.timer; JS's are the globals of timers.ts): `require("timer")`.
-- `timer.after(ms, fn, ...)` / `timer.every(ms, fn, ...)` / `timer.immediate(fn, ...)` give a Timer handle.

--- A delay in ms: 1 unless it is between 1 and 2³¹ - 1, as in Node.
local function toDelay(ms)
    local delay = tonumber(ms)
    if delay == nil or delay ~= delay or delay < 1 or delay > 2147483647 then return 1 end
    return delay
end

local Timer = { __name = "Timer" }
Timer.__index = Timer

local function arm(t, reuse)
    t.id = loop.schedule(t._fire, t._ticks, t._repeat, t._ref, reuse)
    t._active = true
end

local function newTimer(ms, fn, args, repeating)
    if type(ms) ~= "number" then error(invalidArg("ms", "number", ms, 3), 0) end
    if type(fn) ~= "function" then error(invalidCallback(fn, 3), 0) end
    local t = setmetatable({ _ref = true, _repeat = repeating, _active = false, _ticks = ticksOf(toDelay(ms)) }, Timer)
    t._fire = function()
        if not repeating then t._active = false end
        fn(unpack(args, 1, args.n))
    end
    arm(t, 0)
    return t
end

--- Stop it; nothing happens for a timer that already ran or was cancelled.
function Timer:cancel()
    if not self._active then return self end
    self._active = false
    if self._immediate then clearImmediateCallback(self.id) else loop.cancel(self.id) end
    return self
end

--- Keep the process alive while it is pending (the default). An immediate keeps it alive anyway (only the flag).
function Timer:ref()
    self._ref = true
    if self._active and not self._immediate then loop.ref(self.id, true) end
    return self
end

--- Let the process end while it is pending.
function Timer:unref()
    self._ref = false
    if self._active and not self._immediate then loop.ref(self.id, false) end
    return self
end

function Timer:hasRef() return self._ref end

--- Whether it is still pending (an `every` until it is cancelled).
function Timer:isActive() return self._active end

--- Start its countdown again, also after it ran or was cancelled (an immediate: nothing).
function Timer:reset()
    if self._immediate then return self end
    if not (self._active and host.timerRefresh(self.id)) then arm(self, self._active and self.id or 0) end
    return self
end

local timerModule = {
    Timer = Timer,
    after = function(ms, fn, ...) return newTimer(ms, fn, pack(...), false) end,
    every = function(ms, fn, ...) return newTimer(ms, fn, pack(...), true) end,
    immediate = function(fn, ...)
        if type(fn) ~= "function" then error(invalidCallback(fn, 2), 0) end
        local args = pack(...)
        local t = setmetatable({ _ref = true, _immediate = true, _active = true }, Timer)
        t.id = setImmediateCallback(function()
            t._active = false
            fn(unpack(args, 1, args.n))
        end, pack())
        return t
    end,
}

-- ── Output: print, io ─────────────────────────────────────────────────────────────

--- Write the arguments to standard output, separated by tabs, with a newline.
function print(...)
    process.stdout:write(joined("\t", ...) .. "\n")
end

-- ── io ──────────────────────────────────────────────────────────────────────────
-- Lua's io over the ROM libraries internal/file (io.open & co.) and internal/stream (the standard streams as files),
-- loaded with their first use. io.read / io.write / io.lines() use the default files io.input() / io.output(),
-- standard input and output unless switched.

-- Not the global require: CraftOS removes it, and its programs still print through process.stdout.
local requireTable
local function files() return requireTable("internal/file") end
local function streams() return requireTable("internal/stream") end

local defaultFiles = {}

--- "file", "closed file" or nil. A stream first: internal/stream is loaded already where the default files are
--- streams (CraftOS's programs, whose require is CC's), internal/file only once a file was opened.
local function fileType(value)
    local kind = streams().type(value)
    if kind ~= nil or type(value) ~= "table" or getmetatable(value) == nil then return kind end
    return files().type(value)
end

--- io.input / io.output: the default file, switched to `file` (a file, or a name opened in `mode`) if given.
local function switchDefault(which, stream, mode, file)
    if file ~= nil then
        if type(file) == "string" then
            local opened, err = files().open(file, mode)
            if opened == nil then error(tostring(err), 3) end
            defaultFiles[which] = opened
        elseif fileType(file) ~= nil then
            defaultFiles[which] = file
        else
            error("bad argument #1 to '" .. which .. "' (FILE* expected, got " .. type(file) .. ")", 3)
        end
    end
    return defaultFiles[which] or process[stream]
end

local function defaultFile(which, stream)
    local file = defaultFiles[which] or process[stream]
    if fileType(file) == "closed file" then
        error("default " .. which .. " file is closed", 3)
    end
    return file
end

io = setmetatable({
    input = function(file) return switchDefault("input", "stdin", "r", file) end,
    output = function(file) return switchDefault("output", "stdout", "w", file) end,
    --- Read the default input in the formats ("l" a line, "L" with its newline, "n" a number, "a" all, a count of
    --- bytes; "l" by default).
    read = function(...) return defaultFile("input", "stdin"):read(...) end,
    --- Write strings and numbers to the default output: the file, or nil and the error.
    write = function(...) return defaultFile("output", "stdout"):write(...) end,
    --- An iterator over the file `filename` (closed at its end), or the default input without one: each call reads
    --- in the formats ("l" by default).
    lines = function(filename, ...)
        -- Tail calls, so that an error's level names the caller.
        if filename ~= nil then return files().lines(filename, ...) end
        return defaultFile("input", "stdin"):lines(...)
    end,
    open = function(filename, mode) return files().open(filename, mode) end,
    --- Run a command line through bash with its output ("r") or input ("w") as a file; closing it waits for the
    --- command: true, or nil, then "exit" and the status or "signal" and its number.
    popen = function(command, mode) return requireTable("internal/popen").popen(command, mode) end,
    --- Close `file`, or the default output.
    close = function(file)
        if file == nil then file = defaultFile("output", "stdout") end
        if fileType(file) == nil then
            error("bad argument #1 to 'close' (FILE* expected, got " .. type(file) .. ")", 2)
        end
        return file:close()
    end,
    --- "file", "closed file", or nil for anything that is not a file.
    type = fileType,
}, {
    -- io.stdin, io.stdout, io.stderr: the process's streams (made on first use).
    __index = function(_, key)
        if key == "stdin" or key == "stdout" or key == "stderr" then return process[key] end
        return nil
    end,
})

-- ── os ─────────────────────────────────────────────────────────────────────────

os = {
    --- End the process with an exit code (`process.exitCode`, else 0, by default; true is 0, false 1).
    exit = function(code) exitNow(code) end,
    --- Remove a file or an empty directory: true, or `nil, err`.
    remove = function(filename)
        expect(1, filename, "string", "remove")
        return require("fs").remove(filename)
    end,
    --- Rename a file or directory: true, or `nil, err`.
    rename = function(oldname, newname)
        expect(1, oldname, "string", "rename")
        expect(2, newname, "string", "rename")
        return require("fs").rename(oldname, newname)
    end,
    --- Run a command line through bash and wait for it: true, or nil, then "exit" and the status or "signal" and its
    --- number. Without a command: true (there is a shell).
    execute = function(command) return requireTable("internal/popen").execute(command) end,
    getenv = function(name)
        expect(1, name, "string", "getenv")
        return env[name]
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

-- ── Modules (Q28) ──────────────────────────────────────────────────────────────────
-- `require(name)`: a module of this runtime, a native module, or a Lua file: relative to the requiring chunk
-- (`./x`, `../x`), absolute, or a name on `require.paths` (`/rom/lib`), as `name.lua` or `name/init.lua`. A file's
-- chunk gets `name, path` and returns the module (nothing: true).

local engineModules = {
    ["internal/events"] = events,
    ["internal/loop"] = loop,
    ["internal/timer"] = timerModule,
    ["internal/process"] = internalProcess,
    ["internal/async"] = asyncModule,
    -- Lua's JSON (lang.lua.LuaJson), wrapped by /rom/lib/json.lua; JS has its built-in JSON.
    ["internal/json"] = { decode = host.jsonDecode, encode = host.jsonEncode },
}
local cache = {}
local LOADING = {}

--- The directory of the chunk that called require (level: of the caller), or "".
local function callerDir(level)
    local frame = getinfo(level + 1, "S")
    local source = frame and frame.source
    if type(source) ~= "string" or sub(source, 1, 2) ~= "@/" then return "" end
    return match(sub(source, 2), "^(.*)/[^/]*$") or ""
end

local function notFound(name, level)
    error(makeError("Error", "MODULE_NOT_FOUND", "Cannot find module '" .. name .. "'", level + 1), 0)
end

local function resolve(name, dir)
    local engine = engineModules[name]
    if engine ~= nil then return nil, engine end
    local native = host.native(name)
    if native ~= nil then return nil, native end
    local paths = requireTable.paths
    if type(paths) ~= "table" then paths = {} end
    return host.find(name, dir, paths)
end

local function load(name, dir, uncached, level)
    local path, module = resolve(name, dir)
    if module ~= nil then return module end
    if path == nil then notFound(name, level + 1) end
    if not uncached then
        local cached = cache[path]
        if cached == LOADING then error("loop while loading module '" .. name .. "'", level + 1) end
        if cached ~= nil then return cached end
        cache[path] = LOADING
    end
    local ok, result = pcall(function() return host.loadFile(path)(name, path) end)
    if not ok then
        if not uncached then cache[path] = nil end
        error(result, 0)
    end
    if result == nil then result = true end
    if not uncached then cache[path] = result end
    return result
end

requireTable = setmetatable({
    paths = { "/rom/lib" },
    cache = cache,
    uncached = function(name)
        expect(1, name, "string", "uncached")
        return load(name, callerDir(2), true, 2)
    end,
    resolve = function(name)
        expect(1, name, "string", "resolve")
        local path, module = resolve(name, callerDir(2))
        if module ~= nil then return name end
        if path == nil then notFound(name, 2) end
        return path
    end,
}, {
    __call = function(_, name)
        expect(1, name, "string", "require")
        return load(name, callerDir(2), false, 2)
    end,
})
require = requireTable

-- The standard streams are made on first use (internal/stream): a program that never touches them pays nothing.
setmetatable(process, {
    __index = function(_, key)
        if key ~= "stdin" and key ~= "stdout" and key ~= "stderr" then return nil end
        local stream = requireTable("internal/stream").stdio(key)
        rawset(process, key, stream)
        return stream
    end,
})

-- ── Entry points of the loop (LuaGuest) ─────────────────────────────────────────────────

return {
    --- Run a program: its chunk as the main task (with the arguments as `...`), then a `main(args, cwd)` it
    --- returns in a table. The process stays alive while the main task waits.
    main = function(chunk, ...)
        local task = newTask("main", function(...)
            local result = chunk(...)
            if type(result) == "table" and type(result.main) == "function" then
                return result.main({ ... }, info.cwd)
            end
        end, pack(...), nil)
        task._handle = host.handle()
        step(task, task._args)
        drain()
    end,
    event = function(name, ...)
        callListeners(name, pack(...))
        if anyListener ~= nil then
            local args = pack(name, ...)
            step(newTask(name, anyListener, args, nil), args)
        end
        drain()
    end,
    timer = function(id)
        local fn = timers[id]
        if fn == nil then return end
        if not host.timerPending(id) then timers[id] = nil end
        entry("timer", fn)
    end,
    immediate = function(id)
        local found = immediates[id]
        if found == nil then return end
        immediates[id] = nil
        entry("immediate", found.fn, unpack(found.args, 1, found.args.n))
    end,
    settle = function(id, ok, ...)
        local callback = operations[id]
        if callback == nil then return end
        operations[id] = nil
        if ok then entry("settle", callback, nil, ...) else entry("settle", callback, ...) end
    end,
    signal = function(name, number)
        entry(name, emitProcess, name, name, number)
    end,
    --- The process is ending with `code` (negative: its natural end, with process.exitCode): the 'exit'
    --- listeners run once; the final exit code.
    exit = function(code)
        if not exiting then
            exiting = true
            finalCode = runExit(code >= 0 and code or nil)
        end
        return finalCode or exitCode()
    end,
}
