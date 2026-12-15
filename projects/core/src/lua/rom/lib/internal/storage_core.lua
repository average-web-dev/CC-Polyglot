-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- What `storage` and `storage/async` share (internal/storage.ts in Lua). The files are Java's `internal/storage`
--- (atomic replacement, the fallback after a restart, journals, lock files); this turns values into JSON text and
--- back, waits for locks and calls the caller's functions. A flavour says how to wait: `storage` sleeps the process,
--- `storage/async` the task.

local native = require("internal/storage")
local json = require("json")
local errors = require("internal/errors")
local validators = require("internal/validators")
local system = require("system")
local process = require("process")
local async = require("internal/async")

local M = {}

M.DIR = native.DIR
M.DEFAULT_LOCK_TIMEOUT = native.DEFAULT_LOCK_TIMEOUT
--- Milliseconds between two tries for a lock in a task: a tick.
local LOCK_RETRY = 50
--- The largest indent of the JSON, as JSON.stringify's.
local MAX_INDENT = 10

M.blocking = { async = false, wait = function() system.sleep(1) end }
M.tasks = { async = true, wait = function() async.sleep(LOCK_RETRY) end }

local function now() return system.epoch("utc") end

local function storageError(code, message, file)
    return errors.new("StorageError", code, message, 3, { path = file })
end

-- ── options ─────────────────────────────────────────────────────────────────────────────────────────────────────────

function M.indentOf(options)
    if options == nil then return 0 end
    validators.validateTable(options, "options")
    if options.indent == nil then return 0 end
    validators.validateInteger(options.indent, "options.indent", 0, MAX_INDENT)
    return options.indent
end

function M.timeoutOf(options)
    if options == nil then return M.DEFAULT_LOCK_TIMEOUT end
    validators.validateTable(options, "options")
    if options.timeout == nil then return M.DEFAULT_LOCK_TIMEOUT end
    validators.validateInteger(options.timeout, "options.timeout", 0)
    return options.timeout
end

function M.journalSpec(name, options)
    local file = native.journalFile(name)
    if options == nil then return { file = file, json = false } end
    validators.validateTable(options, "options")
    if options.limit ~= nil then validators.validateInteger(options.limit, "options.limit", 0) end
    local asJson = options.json
    if asJson == nil then asJson = false end
    validators.validateBoolean(asJson, "options.json")
    return { file = file, limit = options.limit, json = asJson }
end

-- ── values ──────────────────────────────────────────────────────────────────────────────────────────────────────────

local function encode(value, indent)
    if value == nil then
        errors.raise(errors.invalidArgType("value", { "table", "string", "number", "boolean" }, value, 3))
    end
    local ok, text = pcall(json.encode, value, indent > 0 and { indent = indent } or nil)
    if not ok then
        local message = type(text) == "table" and text.message or tostring(text)
        errors.raise(errors.invalidArgValue("value", value, "cannot be stored as JSON: " .. message, 3))
    end
    return text
end

--- The stored value, or nil; a damaged file with nothing to fall back to is a StorageError.
function M.get(file)
    local ok, text = pcall(native.get, file)
    if not ok then
        if type(text) == "table" and text.code == "ERR_STORAGE_INVALID" then
            errors.raise(storageError(text.code, text.message, file))
        end
        error(text, 0)
    end
    if text == nil then return nil end
    return json.decode(text)
end

function M.set(file, value, indent)
    native.set(file, encode(value, indent))
end

M.delete = native.delete

-- ── locks ───────────────────────────────────────────────────────────────────────────────────────────────────────────

local function lockedError(file, holder)
    local by = ""
    if holder == process.pid then
        by = " by this process"
    elseif holder ~= nil then
        by = " by process " .. holder
    end
    return storageError("ERR_STORAGE_LOCKED", file .. " is locked" .. by, file)
end

local function settled(ok, ...)
    if not ok then error((...), 0) end
    return ...
end

--- Run `body` holding the lock of `file`. A blocking caller that holds it already enters again; a task waits until
--- the process's other task work released it. A blocking caller finding it held by the process's own task work fails
--- at once: waiting would block the holder.
function M.withLock(flavour, file, timeout, body)
    local deadline = now() + timeout
    while true do
        local attempt = native.lock(file, flavour.async)
        if attempt.state == "entered" then return body() end
        if attempt.state == "acquired" then break end
        if attempt.state == "blocked" or now() >= deadline then errors.raise(lockedError(file, attempt.holder)) end
        flavour.wait()
    end
    local results = table.pack(pcall(body))
    native.unlock(file)
    return settled(table.unpack(results, 1, results.n))
end

--- Read, change and write the value under the lock; `fn` returning nil deletes it.
function M.update(flavour, file, fn, indent, timeout)
    validators.validateFunction(fn, "fn")
    return M.withLock(flavour, file, timeout, function()
        local value = fn(M.get(file))
        if value == nil then
            native.delete(file)
        else
            native.set(file, encode(value, indent))
        end
        return value
    end)
end

--- The caller's function under the lock of `name` (`storage.lock`).
function M.lock(flavour, name, fn, timeout)
    local file = native.valueFile(name)
    validators.validateFunction(fn, "fn")
    return M.withLock(flavour, file, timeout, fn)
end

-- ── journals ────────────────────────────────────────────────────────────────────────────────────────────────────────

local function lines(spec, entries)
    local list = setmetatable({}, json.array_mt)
    for i = 1, #entries do list[i] = spec.json and encode(entries[i], 0) or entries[i] end
    return list
end

--- The newest `limit` entries, oldest first.
function M.read(spec)
    local entries = native.readJournal(spec.file, spec.limit, spec.json)
    if spec.json then
        for i = 1, #entries do entries[i] = json.decode(entries[i]) end
    end
    return entries
end

--- Append entries under the lock; once the journal is 25 % over its limit, it is cut back to the newest `limit`.
function M.append(flavour, spec, entries)
    local text = lines(spec, entries)
    if #text == 0 then return end
    M.withLock(flavour, spec.file, M.DEFAULT_LOCK_TIMEOUT, function()
        native.appendJournal(spec.file, text, spec.limit, spec.json)
    end)
end

--- Replace the journal's entries (atomically, under the lock).
function M.rewrite(flavour, spec, entries)
    validators.validateTable(entries, "entries")
    local text = lines(spec, entries)
    M.withLock(flavour, spec.file, M.DEFAULT_LOCK_TIMEOUT, function()
        native.rewriteJournal(spec.file, text, spec.limit)
    end)
end

function M.clear(flavour, spec)
    M.withLock(flavour, spec.file, M.DEFAULT_LOCK_TIMEOUT, function() native.delete(spec.file) end)
end

-- ── the error style (Q1 of 20.L L6) ─────────────────────────────────────────────────────────────────────────────────

--- An error of the caller's own function, carried out of the lock to be raised as it is.
local Raised = {}

local function callersOwn(fn)
    validators.validateFunction(fn, "fn")
    return function(...)
        local results = table.pack(pcall(fn, ...))
        if not results[1] then error(setmetatable({ err = results[2] }, Raised), 0) end
        return table.unpack(results, 2, results.n)
    end
end

--- What a program must expect: a damaged value, a lock not released in time, a file system error.
local function expected(e)
    return errors.isSystemError(e) or (type(e) == "table" and type(e.code) == "string"
        and e.code:sub(1, #"ERR_STORAGE_") == "ERR_STORAGE_")
end

--- `op(…)`'s results, or nil and the error for an expected failure; a misuse and the caller's own errors are raised.
local function attempt(op, ...)
    local results = table.pack(pcall(op, ...))
    if results[1] then return table.unpack(results, 2, results.n) end
    local e = results[2]
    if getmetatable(e) == Raised then error(e.err, 0) end
    if expected(e) then return nil, e end
    error(e, 0)
end

local function done(op, ...)
    local ok, err = attempt(function(...)
        op(...)
        return true
    end, ...)
    return ok, err
end

--- The module over a flavour: `storage` (blocking) or `storage/async` (in a task).
function M.module(flavour)
    local storage = { DIR = M.DIR }

    --- The value `name`: a relative name is a file under /var/lib, an absolute path is used as it is.
    function storage.open(name, options)
        local file = native.valueFile(name)
        local indent = M.indentOf(options)
        local value = { path = file }
        function value:get() return attempt(M.get, file) end
        function value:set(v) return done(M.set, file, v, indent) end
        function value:update(fn, lockOptions)
            local timeout = M.timeoutOf(lockOptions)
            return attempt(M.update, flavour, file, callersOwn(fn), indent, timeout)
        end
        function value:delete() return done(native.delete, file) end
        return value
    end

    --- The journal `name`: a relative name is `/var/lib/<name>.log`, an absolute path is used as it is.
    function storage.journal(name, options)
        local spec = M.journalSpec(name, options)
        local journal = { path = spec.file, limit = spec.limit }
        function journal:append(...) return done(M.append, flavour, spec, table.pack(...)) end
        function journal:read() return attempt(M.read, spec) end
        function journal:rewrite(entries) return done(M.rewrite, flavour, spec, entries) end
        function journal:clear() return done(M.clear, flavour, spec) end
        return journal
    end

    --- Run `fn` holding the lock of `name`, and return what it returns.
    function storage.lock(name, fn, options)
        local timeout = M.timeoutOf(options)
        return attempt(M.lock, flavour, name, callersOwn(fn), timeout)
    end

    return storage
end

return M
