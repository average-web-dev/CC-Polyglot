-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `child_process`: run other programs, in any language (child_process.ts in Lua).
---
--- ```lua
--- local child = child_process.spawn("ls", { "-l" })                     -- output through a pipe
--- child.stdout:on("data", function(d) … end) child:on("exit", function(code) … end)
--- local result = child_process.spawnSync("ls", {}, { stdio = "pipe" })   -- result.status, result.stdout
--- child_process.exec("ls /rom", function(err, stdout, stderr) … end)     -- a command line, through bash -c
--- local code = child_process.run("edit", { "notes.txt" })               -- run here and wait: its exit code
--- ```
---
--- A child is a process of its own, in its parent's process group and session unless `detached`. `stdio` picks its
--- streams: "pipe" (native pipes: child.stdin / child.stdout / child.stderr), "inherit" (the parent's), "ignore", a
--- list of those and streams `{ stdin, stdout, stderr }`, or a TTY (it then leads a new session there, unless it is
--- the parent's). A running child keeps its parent running. Unlike JS's, a Lua parent runs one program, so there is no
--- job control here: the shell's (bash) does that.

local events = require("events")
local errors = require("internal/errors")
local validators = require("internal/validators")
local stream = require("internal/stream")
local bus = require("internal/events")
local loop = require("internal/loop")
local kernel = require("internal/kernel")
local pty = require("internal/pty")
local fs = require("fs")
local path = require("path")
local Signal = require("system").Signal

local EventEmitter = events.EventEmitter
local M = {}

local BASH = "/rom/bin/bash"
local DEFAULT_PATH = "/rom/os/bin:/rom/bin:/rom/games"
local DEFAULT_MAX_BUFFER = 1024 * 1024
-- The extensions a bare program name is tried with, after the name itself: JS's as the shell finds them first.
local PROGRAM_EXTENSIONS = { ".js", "", ".lua" }
local SIGNAL_EXIT_BASE = 128

-- ── Finding programs ────────────────────────────────────────────────────────────

local function notFound(program, level)
    return errors.new("Error", "ENOENT", "spawn " .. program .. " ENOENT", (level or 1) + 1,
        { syscall = "spawn " .. program, path = program })
end

local function isFile(file)
    return fs.existsSync(file) and not fs.statSync(file):isDirectory()
end

local function withExtension(base)
    for _, extension in ipairs(PROGRAM_EXTENSIONS) do
        if isFile(base .. extension) then return base .. extension end
    end
    return nil
end

--- The absolute path of `program` as the shell finds it: a name with a slash is a path from `cwd`, a bare name is
--- looked up on `PATH`. Raises ENOENT if there is none.
local function resolveProgram(program, cwd, searchPath, level)
    local found
    if string.find(program, "/", 1, true) then
        found = withExtension(path.resolve(cwd, program))
    else
        for dir in string.gmatch(searchPath or process.env.PATH or DEFAULT_PATH, "[^:]+") do
            found = withExtension(path.resolve(cwd, dir, program))
            if found ~= nil then break end
        end
    end
    if found == nil then errors.raise(notFound(program, (level or 1) + 1)) end
    return found
end

-- ── Children ────────────────────────────────────────────────────────────────────

-- The children of this process by pid, each with an `_exited(status)`.
local children = {}
local reaping = false

local function applyStatuses(statuses)
    for _, status in ipairs(statuses) do
        local child = children[status.pid]
        if child ~= nil and status.state == "exited" then
            children[status.pid] = nil
            child:_exited(status)
        end
    end
end

local function reapAll()
    applyStatuses(kernel.reap())
end

local function signalName(signal)
    for name, number in pairs(Signal) do
        if signal == name or signal == number then return name end
    end
    return nil
end

local function invalidStdio(stdio, level)
    errors.raise(errors.invalidArgValue("options.stdio", stdio,
        "must be 'pipe', 'inherit', 'ignore', a TTY or a list of those and streams", (level or 1) + 1))
end

local function isTtyHandle(value)
    return type(value) == "table" and type(value.getStdin) == "function"
end

--- What the kernel is given for one of our streams: a TTY stream's TTY handle, else the native pipe behind it; nil
--- for anything else.
local function nativeOf(value)
    if type(value) ~= "table" then return nil end
    local class = getmetatable(value)
    if class == stream.TtyReadStream or class == stream.TtyWriteStream then return rawget(value, "_tty") end
    return value.pipe or rawget(value, "_pipe")
end

--- The kernel's streams for `stdio` (not a TTY), and the parent's ends of the pipes.
local function streamsFor(stdio, level)
    local entries
    if type(stdio) == "string" then entries = { stdio, stdio, stdio }
    elseif type(stdio) == "table" and getmetatable(stdio) == nil then entries = stdio
    else invalidStdio(stdio, level + 1) end
    local ends = { outputs = {} }
    local streams = {}

    local entry = entries[1] or "pipe"
    if entry == "pipe" then
        local pipe = pty.createPipe()
        streams.stdin = pipe
        ends.stdin = stream.PipeWriteStream.new(pipe, 0)
    elseif entry == "inherit" or entry == "ignore" then
        streams.stdin = entry
    elseif nativeOf(entry) ~= nil then
        streams.stdin = nativeOf(entry)
    else
        invalidStdio(stdio, level + 1)
    end

    for index, name in ipairs({ "stdout", "stderr" }) do
        entry = entries[index + 1] or "pipe"
        if entry == "pipe" then
            local pipe = pty.createPipe()
            streams[name] = pipe
            ends[name] = stream.ReadStream.new(pipe)
            ends.outputs[#ends.outputs + 1] = pipe
        elseif entry == "inherit" or entry == "ignore" then
            streams[name] = entry
        elseif nativeOf(entry) ~= nil then
            streams[name] = nativeOf(entry)
        else
            invalidStdio(stdio, level + 1)
        end
    end
    return streams, ends
end

--- Create the child's process (not started) and what to start it with.
local function prepare(program, args, options, defaultStdio, level)
    level = level + 1
    validators.validateTable(args, "args")
    options = options or {}
    local cwd = options.cwd or process.cwd()
    -- As in Node, a PATH given to the child is the one it is looked up on.
    local resolved = resolveProgram(program, cwd, options.env and options.env.PATH, level)
    local stdio = options.stdio or defaultStdio
    local spawnOptions = { argv = { "bash", resolved }, cwd = cwd }
    for _, arg in ipairs(args) do spawnOptions.argv[#spawnOptions.argv + 1] = arg end

    local streams, ends, tty
    local ownTty = kernel.stdio().tty
    if getmetatable(stdio) == stream.TTY or isTtyHandle(stdio) then
        local handle = getmetatable(stdio) == stream.TTY and stdio.handle or stdio
        tty = stream.ttyOf(handle)
        streams = { stdin = handle, stdout = handle, stderr = handle }
        ends = { outputs = {} }
        if ownTty == nil or handle:getId() ~= ownTty:getId() then spawnOptions.session = { tty = handle } end
    else
        streams, ends = streamsFor(stdio, level)
        tty = ownTty ~= nil and stream.ttyOf(ownTty) or nil
    end
    if options.detached then
        -- A session without a controlling TTY (Lua tables cannot hold nil: false names no TTY too).
        spawnOptions.session = { tty = false }
        tty = nil
    end

    local env = {}
    for name, value in pairs(process.env) do env[name] = value end
    for name, value in pairs(options.env or {}) do env[name] = value end
    local info = kernel.spawn(spawnOptions)
    local start = {
        program = resolved, env = env,
        stdin = streams.stdin, stdout = streams.stdout, stderr = streams.stderr,
    }
    return info.pid, start, ends, tty
end

--- Start the created process `pid`; a failed start discards it.
local function startChild(pid, start, record)
    children[pid] = record
    if not reaping then
        reaping = true
        bus.on("cc:child", reapAll)
    end
    local ok, err = pcall(kernel.start, pid, start)
    if not ok then
        children[pid] = nil
        kernel.exit(pid)
        error(err, 0)
    end
end

-- ── ChildProcess ────────────────────────────────────────────────────────────────

--- A running (or finished) child program, as spawn() and exec() return it: "exit" says how it ended, "close" follows
--- once its piped output has been delivered.
local ChildProcess = setmetatable({}, { __index = EventEmitter })
ChildProcess.__index = ChildProcess
M.ChildProcess = ChildProcess

function ChildProcess._new(pid, ends, tty)
    return setmetatable({
        _events = {}, pid = pid, tty = tty, stdin = ends.stdin, stdout = ends.stdout, stderr = ends.stderr,
        exitCode = nil, signalCode = nil, killed = false, _outputs = ends.outputs, _ended = false,
    }, ChildProcess)
end

--- Send the child a signal (default "SIGTERM"), as process.kill(child.pid, signal). False if it already exited.
function ChildProcess:kill(signal)
    signal = signal or "SIGTERM"
    local name = signalName(signal)
    if name == nil then
        if type(signal) ~= "number" then validators.validateString(signal, "signal") end
        errors.raise(errors.new("TypeError", "ERR_UNKNOWN_SIGNAL", "Unknown signal: " .. tostring(signal), 2))
    end
    if self._ended or not kernel.kill(self.pid, name) then return false end
    if name ~= "SIGCONT" and name ~= "SIGSTOP" and name ~= "SIGTSTP" then self.killed = true end
    return true
end

function ChildProcess:_exited(status)
    self._ended = true
    if status.signal ~= nil then self.signalCode = status.signal else self.exitCode = status.code end
    for _, pipe in ipairs(self._outputs) do pipe:close() end
    if self._handle ~= nil then loop.handleClose(self._handle) end
    self:emit("exit", self.exitCode, self.signalCode)
    local open = 0
    for _, output in ipairs({ self.stdout, self.stderr }) do
        if output ~= nil then open = open + 1 end
    end
    if open == 0 then
        self:emit("close", self.exitCode, self.signalCode)
        return
    end
    -- As in Node, "close" comes once the child's output has been delivered: after its streams ended.
    local function ended()
        open = open - 1
        if open == 0 then self:emit("close", self.exitCode, self.signalCode) end
    end
    for _, output in ipairs({ self.stdout, self.stderr }) do
        if output ~= nil then
            output:once("end", ended)
            output:resume()
        end
    end
end

--- Start a program and return at once: a ChildProcess. Without a "data" listener its piped output is kept until it
--- is read.
function M.spawn(program, args, options)
    local pid, start, ends, tty = prepare(program, args or {}, options, "pipe", 2)
    local child = ChildProcess._new(pid, ends, tty)
    startChild(pid, start, child)
    -- A running child keeps this process alive, as in Node.
    child._handle = loop.handle()
    return child
end

-- ── spawnSync ───────────────────────────────────────────────────────────────────

local function maxBufferError(name)
    return errors.new("RangeError", "ERR_CHILD_PROCESS_STDIO_MAXBUFFER", name .. " maxBuffer length exceeded")
end

--- Run a program and wait for it, with the caller's streams unless `options.stdio` says otherwise:
--- `{ pid, status, signal, stdout, stderr, error }`. `options.input`: what a piped stdin reads; `options.maxBuffer`:
--- the most characters collected from a piped output (1 MiB), beyond which the child is ended.
function M.spawnSync(program, args, options)
    options = options or {}
    local ok, pid, start, ends = pcall(prepare, program, args or {}, options, "inherit", 3)
    if not ok then
        if type(pid) == "table" and pid.code == "ENOENT" then
            return { pid = 0, status = nil, signal = nil, stdout = "", stderr = "", error = pid }
        end
        error(pid, 0)
    end
    local maxBuffer = options.maxBuffer or DEFAULT_MAX_BUFFER
    local result, failure
    startChild(pid, start, { _exited = function(_, status) result = status end })
    if ends.stdin ~= nil then
        -- The child reads its input while it runs: a big input waits for room in the pipe.
        if options.input ~= nil then ends.stdin:write(options.input) end
        ends.stdin:close()
    end

    -- This process blocks while the child runs (no listener runs): it reads the pipes itself.
    local readers = {}
    for _, name in ipairs({ "stdout", "stderr" }) do
        if ends[name] ~= nil then
            readers[#readers + 1] = { name = name, pipe = ends[name]._pipe, parts = {}, size = 0, ended = false }
        end
    end
    local function readAll()
        for _, reader in ipairs(readers) do
            while not reader.ended do
                local chunk = reader.pipe:tryRead()
                if chunk == nil then
                    reader.ended = true
                elseif chunk == "" then
                    break
                elseif reader.size < maxBuffer then
                    if reader.size + #chunk > maxBuffer then
                        chunk = string.sub(chunk, 1, maxBuffer - reader.size)
                        if failure == nil then
                            failure = maxBufferError(reader.name)
                            kernel.kill(pid, "SIGTERM")
                        end
                    end
                    reader.parts[#reader.parts + 1] = chunk
                    reader.size = reader.size + #chunk
                end
            end
        end
    end
    while result == nil do
        readAll()
        -- Wait for the child, or for output: a pipe that has some already is read again at once.
        local pipes, ready = {}, false
        for _, reader in ipairs(readers) do
            if not reader.ended then
                if reader.pipe:notifyReadable() then pipes[#pipes + 1] = reader.pipe:getId() else ready = true end
            end
        end
        if not ready then
            -- An empty table would not read as a list: no pipes is no argument.
            local statuses = kernel.waitChild(#pipes > 0 and pipes or nil)
            if statuses ~= nil then applyStatuses(statuses) end
        end
    end
    for _, pipe in ipairs(ends.outputs) do pipe:close() end
    readAll()
    local out = { pid = pid, status = result.signal == nil and result.code or nil, signal = result.signal,
        stdout = "", stderr = "", error = failure }
    for _, reader in ipairs(readers) do out[reader.name] = table.concat(reader.parts) end
    return out
end

-- ── exec, execSync, run ─────────────────────────────────────────────────────────

--- An error for a command that failed (Node's exec / execSync).
local function commandFailed(command, status, stdout, stderr)
    return errors.new("Error", status, "Command failed: " .. command .. "\n" .. stderr, 3,
        { status = status, stdout = stdout, stderr = stderr, cmd = command })
end

local function exitStatus(result)
    if result.status ~= nil then return result.status end
    return SIGNAL_EXIT_BASE + (Signal[result.signal] or 0)
end

--- Run a command line through `bash -c` and collect its output: `callback(err, stdout, stderr)`.
function M.exec(command, options, callback)
    if type(options) == "function" then callback, options = options, nil end
    validators.validateString(command, "command")
    local spawnOptions = {}
    for key, value in pairs(options or {}) do spawnOptions[key] = value end
    spawnOptions.stdio = "pipe"
    local child = M.spawn(BASH, { "-c", command }, spawnOptions)
    local maxBuffer = (options and options.maxBuffer) or DEFAULT_MAX_BUFFER
    local failure
    local collected = { stdout = {}, stderr = {} }
    local sizes = { stdout = 0, stderr = 0 }
    for _, name in ipairs({ "stdout", "stderr" }) do
        child[name]:on("data", function(chunk)
            if sizes[name] >= maxBuffer then return end
            if sizes[name] + #chunk > maxBuffer then
                chunk = string.sub(chunk, 1, maxBuffer - sizes[name])
                if failure == nil then
                    failure = maxBufferError(name)
                    child:kill("SIGTERM")
                end
            end
            collected[name][#collected[name] + 1] = chunk
            sizes[name] = sizes[name] + #chunk
        end)
    end
    child:on("close", function(code)
        if callback == nil then return end
        local stdout, stderr = table.concat(collected.stdout), table.concat(collected.stderr)
        local status = code or 1
        local err = failure or (status ~= 0 and commandFailed(command, status, stdout, stderr) or nil)
        callback(err, stdout, stderr)
    end)
    return child
end

--- Run a command line through `bash -c`, wait for it and return what it wrote; raises if it fails.
function M.execSync(command, options)
    validators.validateString(command, "command")
    local spawnOptions = { stdio = "pipe" }
    for key, value in pairs(options or {}) do spawnOptions[key] = value end
    local result = M.spawnSync(BASH, { "-c", command }, spawnOptions)
    if result.error ~= nil then errors.raise(result.error) end
    local status = exitStatus(result)
    if status ~= 0 then errors.raise(commandFailed(command, status, result.stdout, result.stderr)) end
    return result.stdout
end

--- Run a program (a path, or a name on PATH) and wait for it, as the shell does: with the caller's streams unless
--- `options.tty` names a TTY. Returns its exit code; raises ENOENT if there is no such program.
function M.run(program, args, options)
    options = options or {}
    local result = M.spawnSync(program, args, { stdio = options.tty or "inherit", cwd = options.cwd })
    if result.error ~= nil then errors.raise(result.error) end
    return exitStatus(result)
end

return M
