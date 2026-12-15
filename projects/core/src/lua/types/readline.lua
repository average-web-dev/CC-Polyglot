-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta readline

---Line input with editing, history and Tab completion on a terminal stream. Positions count from 1.
---@class ReadlineModule
---@field Interface readline.Interface The class of interfaces.
---@field async ReadlineAsyncModule The forms that wait in the task (`readline/async`).
local readline = {}

---Where the cursor is, from the start of the prompt (from 1).
---@class CursorPos
---@field cols integer
---@field rows integer

---Returns the candidates and the end of the line they complete. It may wait in the task (`async.await`).
---@alias Completer fun(line: string): string[], string

---How readline.readline reads a line.
---@class ReadlineOptions
---@field history? string[]|string The history, newest first (lines read are added to it), or a `storage` journal's name for a history that lasts (the newest 100 lines). Default: readline's own history (`readline.history()`).
---@field complete? Completer Tab completion: the candidates for the line, and the end of the line they complete (default: all of it).
---@field default? string The text the line starts with.

---How an interface reads.
---@class InterfaceOptions
---@field input tty.ReadStream|table A stream with "data" / "end" events, like process.stdin.
---@field output? tty.WriteStream|table Where the prompt and the line are drawn.
---@field completer? Completer Tab completion.
---@field terminal? boolean Edit lines on a terminal (key presses, raw mode); default: `output.isTTY`.
---@field history? string[] Initial history, newest first.
---@field historySize? integer Maximum history length (default 30; 0 disables history).
---@field removeHistoryDuplicates? boolean Remove an older copy of an entered line from the history.
---@field prompt? string Default "> ".
---@field crlfDelay? number How long, in ms, a `\r` and a `\n` after it count as one line ending (at least 100).
---@field tabSize? integer How many columns a tab stop is (default 8).

---An interface: reads lines from its input, edits them on a terminal, emits "line", "history", "SIGINT",
---"pause", "resume" and "close".
---@class readline.Interface
---@field input tty.ReadStream|table
---@field output tty.WriteStream|table|nil
---@field terminal boolean Whether lines are edited on a terminal.
---@field line string The line being edited.
---@field cursor integer The cursor within `line`, from 1.
---@field history string[] Past lines, newest first.
---@field historySize integer
---@field historyIndex integer The history entry being shown, from 1; 0 for none.
---@field removeHistoryDuplicates boolean
---@field crlfDelay number
---@field tabSize integer
---@field completer Completer|nil
---@field isCompletionEnabled boolean
---@field closed boolean
---@field paused boolean
---@field columns number The output's width (`math.huge` for none).
local Interface = {}

---An interface reading from `input` (an options table, or the arguments).
---@param input InterfaceOptions|tty.ReadStream|table
---@param output? tty.WriteStream|table
---@param completer? Completer
---@param terminal? boolean
---@return readline.Interface
function Interface.new(input, output, completer, terminal) end

---Add a listener.
---@param event string
---@param listener fun(...: any)
---@return readline.Interface self
function Interface:on(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return readline.Interface self
function Interface:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return readline.Interface self
function Interface:off(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? string
---@return readline.Interface self
function Interface:removeAllListeners(event) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function Interface:emit(event, ...) end

---How many listeners `event` has.
---@param event string
---@return integer
function Interface:listenerCount(event) end

---Set the prompt.
---@param prompt string
function Interface:setPrompt(prompt) end

---The prompt.
---@return string
function Interface:getPrompt() end

---Show the prompt (and the line being edited); resumes a paused interface.
---@param preserveCursor? boolean
function Interface:prompt(preserveCursor) end

---Show `query` and read one line, blocking the process (the interface's events wait meanwhile). The line, or nil and
---an error: `code` "EOF" at the end of input (Ctrl+D on an empty line), "ABORT" on Ctrl+C in a program that handles
---SIGINT (any other gets the signal). `readline/async`'s question() waits in the task instead.
---@param query string
---@param options? table
---@return string|nil line
---@return table|nil err `{ name = "Error", code = "EOF" | "ABORT", message }`.
function Interface:question(query, options) end

---Pause input; a paused interface ignores input.
---@return readline.Interface self
function Interface:pause() end

---Resume input.
---@return readline.Interface self
function Interface:resume() end

---Insert `data` as if typed, or simulate a key (`rl:write(nil, { ctrlKey = true, code = Key.KEY_U })`).
---@param data string|nil
---@param key? table
function Interface:write(data, key) end

---Where the cursor is, from the start of the prompt.
---@return CursorPos
function Interface:getCursorPos() end

---Move below the line being edited and start a new, empty one (without emitting "line").
function Interface:clearLine() end

---Close: restores cooked mode, removes the input listeners, emits "close".
function Interface:close() end

---An interface (`Interface.new`).
---@param input InterfaceOptions|tty.ReadStream|table
---@param output? tty.WriteStream|table
---@param completer? Completer
---@param terminal? boolean
---@return readline.Interface
function readline.createInterface(input, output, completer, terminal) end

---Read one line from process.stdin, edited on process.stdout (history, Tab completion), blocking the process. The
---line, or nil and an error: `code` "EOF" at the end of input (Ctrl+D on an empty line), "ABORT" on Ctrl+C in a
---program that handles SIGINT (any other gets the signal, as from a terminal).
---@param prompt? string Shown before the line (default "").
---@param options? ReadlineOptions
---@return string|nil line
---@return table|nil err `{ name = "Error", code = "EOF" | "ABORT", message }`.
function readline.readline(prompt, options) end

---Add `line` to readline.readline's own history (an empty line or the newest entry again is skipped).
---@param line string
function readline.addHistory(line) end

---A copy of readline.readline's own history, newest first (at most 100 lines).
---@return string[]
function readline.history() end

---Move the cursor of `stream` to column `x`, and row `y` if given (from 1).
---@param stream tty.WriteStream|table|nil
---@param x integer
---@param y? integer
---@return boolean
function readline.cursorTo(stream, x, y) end

---Move the cursor of `stream` by `dx` columns and `dy` rows.
---@param stream tty.WriteStream|table|nil
---@param dx integer
---@param dy integer
---@return boolean
function readline.moveCursor(stream, dx, dy) end

---Clear the line of `stream`: left of the cursor (dir < 0), right of it (dir > 0) or all of it (0).
---@param stream tty.WriteStream|table|nil
---@param dir integer
---@return boolean
function readline.clearLine(stream, dir) end

---Clear `stream` from the cursor down.
---@param stream tty.WriteStream|table|nil
---@return boolean
function readline.clearScreenDown(stream) end

return readline
