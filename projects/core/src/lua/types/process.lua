-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta process

---The process: the global `process`, also `require("process")`.
---@class ProcessModule
---@field pid integer
---@field ppid integer
---@field argv string[] The program and its arguments.
---@field argv0 string
---@field execArgv string[] Always empty.
---@field env table<string, string> The environment.
---@field platform "computercraft"
---@field exitCode integer|nil The code the process ends with (0 if nil).
---@field stdin tty.ReadStream Standard input: a TTY's input stream, or a pipe's (the same methods, `isTTY` false).
---@field stdout tty.WriteStream Standard output: a TTY's output stream, or a pipe's or file's (`write`, `close`).
---@field stderr tty.WriteStream Standard error.
local process = {}

---The working directory.
---@return string
function process.cwd() end

---Change the working directory; raises ENOENT / ENOTDIR.
---@param directory string
function process.chdir(directory) end

---End the process with `code` (`exitCode`, else 0, by default; true is 0, false 1). The "exit" listeners run first.
---@param code? integer|boolean
function process.exit(code) end

---Send a signal (a name or a number; SIGTERM by default) to a process, or with a negative pid to a group.
---@param pid integer
---@param signal? string|integer
---@return true
function process.kill(pid, signal) end

---Listen to "exit" (`fn(code)`) or a signal the process may catch (`fn(name, number)`; replaces its default action).
---@param event string
---@param listener fun(...: any)
---@return ProcessModule
function process.on(event, listener) end

---As `on`.
---@param event string
---@param listener fun(...: any)
---@return ProcessModule
function process.addListener(event, listener) end

---Listen to the next such event only.
---@param event string
---@param listener fun(...: any)
---@return ProcessModule
function process.once(event, listener) end

---Stop listening.
---@param event string
---@param listener fun(...: any)
---@return ProcessModule
function process.off(event, listener) end

---As `off`.
---@param event string
---@param listener fun(...: any)
---@return ProcessModule
function process.removeListener(event, listener) end

---The number of listeners of an event.
---@param event string
---@return integer
function process.listenerCount(event) end

---Call `fn(…)` soon, before timers and events, as a task of its own.
---@param fn fun(...: any)
---@param ... any
function process.nextTick(fn, ...) end

---`{ seconds, nanoseconds }` since an arbitrary time, or since `previous`.
---@param previous? integer[]
---@return integer[]
function process.hrtime(previous) end

---Seconds since the computer started.
---@return number
function process.uptime() end

---Write a warning to stderr: `[code] name: message`.
---@param warning string|table
---@param kind? string
---@param code? string
function process.emitWarning(warning, kind, code) end

return process
