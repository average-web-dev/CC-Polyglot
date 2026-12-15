-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta child_process

---Run other programs, in any language, as processes of their own.
---@class ChildProcessModule
---@field ChildProcess child_process.ChildProcess The class of running children (made by spawn).
local child_process = {}

---Where a child's streams go: "pipe" (a fresh native pipe; the parent gets the other end), "inherit" (the parent's),
---"ignore" (no input, output dropped), a list `{ stdin, stdout, stderr }` of those and streams, or a TTY (it then
---leads a new session there, unless it is the parent's).
---@alias StdioOption "pipe"|"inherit"|"ignore"|tty.TTY|TtyHandle|table

---How a child runs.
---@class SpawnOptions
---@field cwd? string The child's working directory (default: the parent's).
---@field stdio? StdioOption The child's streams (default "pipe" for spawn / execSync, "inherit" for spawnSync).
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
---@field status integer|nil The exit code; nil if a signal ended it.
---@field signal string|nil The signal that ended it.
---@field stdout string What the child wrote (stdio "pipe"; "" otherwise).
---@field stderr string

---How run() runs a program.
---@class RunOptions
---@field tty? tty.TTY|TtyHandle The TTY to run on (default: the caller's streams).
---@field cwd? string The working directory (default: the caller's).

---The reading end of a pipe (a piped child's stdout / stderr): a Lua file. `read` and `lines` wait in the calling task
---(outside a task they block the process) and give nil at the end, once the child closed the pipe or ended and
---everything was read. Listeners of "keydown", "keyup", "mouse" and "paste" get the input decoded as keys (event mode,
---where `read` raises).
---@class child_process.PipeReadable
---@field fd integer
---@field isTTY boolean false.
---@field isRaw boolean false: a pipe has no modes.
local PipeReadable = {}

---Read in the formats ("l" a line, "L" with its newline, "n" a number, "a" the rest, a count of bytes; "l" by default):
---nil for the first one that finds nothing (the end), and none after it.
---@param ... "l"|"L"|"n"|"a"|integer
---@return string|number|nil ...
function PipeReadable:read(...) end

---An iterator reading in the formats ("l" by default) until the end.
---@param ... "l"|"L"|"n"|"a"|integer
---@return fun(): string|number|nil
function PipeReadable:lines(...) end

---A pipe has no position: nil and an `ESPIPE` error.
---@param whence? "set"|"cur"|"end"
---@param offset? integer
---@return nil
---@return FsError
function PipeReadable:seek(whence, offset) end

---Stop reading: the pipe ends (its writer gets `EPIPE`). True.
---@return true
function PipeReadable:close() end

---Add a listener of "keydown", "keyup", "mouse" or "paste".
---@param event "keydown"|"keyup"|"mouse"|"paste"
---@param listener fun(input: TtyKeyInput|TtyMouseInput|TtyPasteInput)
---@return child_process.PipeReadable self
function PipeReadable:on(event, listener) end

---Add a listener for the next event only.
---@param event "keydown"|"keyup"|"mouse"|"paste"
---@param listener fun(input: TtyKeyInput|TtyMouseInput|TtyPasteInput)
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

---Remove the listeners of an event, or of every event.
---@param event? string
---@return child_process.PipeReadable self
function PipeReadable:removeAllListeners(event) end

---How many listeners `event` has.
---@param event string
---@return integer
function PipeReadable:listenerCount(event) end

---A pipe has no modes: nothing to switch.
---@param mode boolean
---@return child_process.PipeReadable self
function PipeReadable:setRawMode(mode) end

---Keep the process running while the stream waits or is in event mode (the default).
---@return child_process.PipeReadable self
function PipeReadable:ref() end

---Let the process end while the stream waits or is in event mode.
---@return child_process.PipeReadable self
function PipeReadable:unref() end

---The writing end of a pipe (a piped child's stdin): a Lua file. A write to a full pipe waits in the calling task
---until the reader caught up (outside a task it blocks the process).
---@class child_process.PipeWritable
---@field fd integer
---@field isTTY boolean false.
---@field columns integer|nil nil: a pipe has no width.
---@field rows integer|nil nil: a pipe has no height.
local PipeWritable = {}

---Write strings and numbers: the stream, for more calls, or nil and the error (`EPIPE` once the reader is gone).
---@param ... string|number
---@return child_process.PipeWritable|nil
---@return FsError|nil
function PipeWritable:write(...) end

---Send what is buffered: true, or nil and the error.
---@return true|nil
---@return FsError|nil
function PipeWritable:flush() end

---How much is buffered before it is sent: "no" (each write, the default), "full" (until `flush` or `close`) or "line"
---(each line). True.
---@param mode "no"|"full"|"line"
---@return true
function PipeWritable:setvbuf(mode) end

---A pipe has no position: nil and an `ESPIPE` error.
---@param whence? "set"|"cur"|"end"
---@param offset? integer
---@return nil
---@return FsError
function PipeWritable:seek(whence, offset) end

---Send what is buffered and close the pipe (JS's `end`, a keyword in Lua): the reader gets the end of input once it
---read what was written. True, or nil and the error.
---@return true|nil
---@return FsError|nil
function PipeWritable:close() end

---A pipe shows no colours.
---@param count? integer
---@return boolean
function PipeWritable:hasColors(count) end

---A running (or finished) child program: "exit" says how it ended (code, signal), "close" follows (its piped output
---stays readable until it is read).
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

---Start a program (a path, or a name on PATH) and return at once; nil and the error if it cannot be started
---(ENOENT: no such program).
---@param program string
---@param args? string[]
---@param options? SpawnOptions
---@return child_process.ChildProcess|nil
---@return table|nil err
function child_process.spawn(program, args, options) end

---Run a program and wait for it, with the caller's streams unless `options.stdio` says otherwise. A status other than
---0 is a result too; nil and the error if it cannot be started (ENOENT) or wrote more than `maxBuffer`
---(`ERR_CHILD_PROCESS_STDIO_MAXBUFFER`, with the result's fields).
---@param program string
---@param args? string[]
---@param options? SpawnSyncOptions
---@return SpawnSyncResult|nil
---@return table|nil err
function child_process.spawnSync(program, args, options) end

---Run a command line through `bash -c`, wait for it and return what it wrote; nil and the error if it fails (a status
---other than 0: `err.code` and `err.status` the exit status, `err.signal`, `err.stdout`, `err.stderr`, `err.cmd`).
---@param command string
---@param options? SpawnSyncOptions
---@return string|nil
---@return table|nil err
function child_process.execSync(command, options) end

---Run a program and wait for it, as the shell does. As Lua's `os.execute`: true when it exited with 0, else nil and
---the error (ENOENT; or `err.code` and `err.status` the exit status, `err.signal` the signal that ended it).
---@param program string
---@param args? string[]
---@param options? RunOptions
---@return true|nil
---@return table|nil err
function child_process.run(program, args, options) end

return child_process
