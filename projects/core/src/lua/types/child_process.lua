-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta child_process

---Run other programs, in any language, as processes of their own.
---@class ChildProcessModule
---@field ChildProcess child_process.ChildProcess The class of running children (made by spawn and exec).
local child_process = {}

---Where a child's streams go: "pipe" (a fresh native pipe; the parent gets the other end), "inherit" (the parent's),
---"ignore" (no input, output dropped), a list `{ stdin, stdout, stderr }` of those and streams, or a TTY (it then
---leads a new session there, unless it is the parent's).
---@alias StdioOption "pipe"|"inherit"|"ignore"|tty.TTY|TtyHandle|table

---How a child runs.
---@class SpawnOptions
---@field cwd? string The child's working directory (default: the parent's).
---@field stdio? StdioOption The child's streams (default "pipe" for spawn / exec / execSync, "inherit" for spawnSync).
---@field detached? boolean A session of its own, without a controlling TTY (no signals from the parent's TTY).
---@field env? table<string, string> Environment variables for the child, over the parent's.

---How a child runs that the caller waits for.
---@class SpawnSyncOptions
---@field cwd? string The child's working directory (default: the parent's).
---@field stdio? StdioOption The child's streams (default "inherit" for spawnSync, "pipe" for execSync).
---@field detached? boolean A session of its own, without a controlling TTY.
---@field env? table<string, string> Environment variables for the child, over the parent's.
---@field input? string What the child reads on a piped stdin; its stdin ends after it.
---@field maxBuffer? integer The most characters collected from a piped output (1 MiB); beyond it the child is ended.

---What spawnSync returns.
---@class SpawnSyncResult
---@field pid integer
---@field status integer|nil The exit code; nil if the program could not be started or a signal ended it.
---@field signal string|nil The signal that ended it.
---@field stdout string What the child wrote (stdio "pipe"; "" otherwise).
---@field stderr string
---@field error table|nil Why the program could not be started (ENOENT), or the output was too long.

---How run() runs a program.
---@class RunOptions
---@field tty? tty.TTY|TtyHandle The TTY to run on (default: the caller's streams).
---@field cwd? string The working directory (default: the caller's).

---The reading end of a pipe (a piped child's stdout / stderr). Listeners of "data" start the flow; "end" follows once
---the writer closed the pipe and everything was read.
---@class child_process.PipeReadable
---@field fd integer
---@field isTTY boolean false.
---@field isRaw boolean false: a pipe has no modes.
---@field readable boolean
---@field readableFlowing boolean|nil nil until someone reads, true while flowing, false once paused.
---@field readableEnded boolean The writer closed the pipe and everything was read.
local PipeReadable = {}

---Add a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeReadable self
function PipeReadable:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeReadable self
function PipeReadable:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeReadable self
function PipeReadable:off(event, listener) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function PipeReadable:emit(event, ...) end

---Remove a listener (`off`).
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeReadable self
function PipeReadable:removeListener(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? string
---@return child_process.PipeReadable self
function PipeReadable:removeAllListeners(event) end

---How many listeners `event` has.
---@param event string
---@return integer
function PipeReadable:listenerCount(event) end

---Stop the flow.
---@return child_process.PipeReadable self
function PipeReadable:pause() end

---Start the flow again.
---@return child_process.PipeReadable self
function PipeReadable:resume() end

---Whether the flow was stopped.
---@return boolean
function PipeReadable:isPaused() end

---Data are strings already: nothing to set.
---@param encoding? string
---@return child_process.PipeReadable self
function PipeReadable:setEncoding(encoding) end

---A pipe has no modes: nothing to switch.
---@param mode boolean
---@return child_process.PipeReadable self
function PipeReadable:setRawMode(mode) end

---Keep the process running while the stream flows (the default).
---@return child_process.PipeReadable self
function PipeReadable:ref() end

---Let the process end while the stream flows.
---@return child_process.PipeReadable self
function PipeReadable:unref() end

---Wait until data is available and return it, or nil at the end. Blocks the process.
---@return string|nil
function PipeReadable:readSync() end

---Stop reading: the listeners go, the stream ends.
---@return child_process.PipeReadable self
function PipeReadable:destroy() end

---The writing end of a pipe (a piped child's stdin). Above the pipe's capacity write() returns false and "drain"
---follows once the reader caught up.
---@class child_process.PipeWritable
---@field fd integer
---@field isTTY boolean false.
---@field writable boolean
---@field writableEnded boolean
---@field columns integer|nil nil: a pipe has no width.
---@field rows integer|nil nil: a pipe has no height.
local PipeWritable = {}

---Add a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeWritable self
function PipeWritable:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeWritable self
function PipeWritable:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeWritable self
function PipeWritable:off(event, listener) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function PipeWritable:emit(event, ...) end

---Remove a listener (`off`).
---@param event string
---@param listener fun(...: any)
---@return child_process.PipeWritable self
function PipeWritable:removeListener(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? string
---@return child_process.PipeWritable self
function PipeWritable:removeAllListeners(event) end

---How many listeners `event` has.
---@param event string
---@return integer
function PipeWritable:listenerCount(event) end

---Write a string. False: the reader is behind, wait for "drain" before writing more.
---@param chunk string
---@param callback? fun(err: table|nil)
---@return boolean
function PipeWritable:write(chunk, callback) end

---Close the pipe (JS's `end`, a keyword in Lua): the reader sees the end of input once it read what was written.
---@param chunk? string|fun()
---@param callback? fun()
---@return child_process.PipeWritable self
function PipeWritable:close(chunk, callback) end

---Close the pipe at once.
---@return child_process.PipeWritable self
function PipeWritable:destroy() end

---A pipe shows no colours.
---@param count? integer
---@return boolean
function PipeWritable:hasColors(count) end

---A running (or finished) child program: "exit" says how it ended (code, signal), "close" follows once its piped
---output has been delivered.
---@class child_process.ChildProcess
---@field pid integer
---@field tty tty.TTY|nil The child's controlling TTY.
---@field stdin child_process.PipeWritable|nil For a piped stdin: write to the child.
---@field stdout child_process.PipeReadable|nil For a piped stdout: what the child writes.
---@field stderr child_process.PipeReadable|nil
---@field exitCode integer|nil Its exit code, once it exited.
---@field signalCode string|nil The signal that ended it.
---@field killed boolean Whether kill() sent it a signal that ends it.
local ChildProcess = {}

---Add a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.ChildProcess self
function ChildProcess:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return child_process.ChildProcess self
function ChildProcess:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return child_process.ChildProcess self
function ChildProcess:off(event, listener) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function ChildProcess:emit(event, ...) end

---Send the child a signal (default "SIGTERM"), as process.kill(child.pid, signal). False if it already exited.
---@param signal? string|integer
---@return boolean
function ChildProcess:kill(signal) end

---Start a program (a path, or a name on PATH) and return at once.
---@param program string
---@param args? string[]
---@param options? SpawnOptions
---@return child_process.ChildProcess
function child_process.spawn(program, args, options) end

---Run a program and wait for it, with the caller's streams unless `options.stdio` says otherwise.
---@param program string
---@param args? string[]
---@param options? SpawnSyncOptions
---@return SpawnSyncResult
function child_process.spawnSync(program, args, options) end

---Run a command line through `bash -c` and collect its output: `callback(err, stdout, stderr)`.
---@param command string
---@param options? SpawnSyncOptions|fun(err: table|nil, stdout: string, stderr: string)
---@param callback? fun(err: table|nil, stdout: string, stderr: string)
---@return child_process.ChildProcess
function child_process.exec(command, options, callback) end

---Run a command line through `bash -c`, wait for it and return what it wrote; raises if it fails.
---@param command string
---@param options? SpawnSyncOptions
---@return string
function child_process.execSync(command, options) end

---Run a program and wait for it, as the shell does; returns its exit code (raises ENOENT if there is none).
---@param program string
---@param args? string[]
---@param options? RunOptions
---@return integer
function child_process.run(program, args, options) end

return child_process
