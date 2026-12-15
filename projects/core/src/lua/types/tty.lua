-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta tty

---Node's tty module for CC TTYs: the streams of a TTY, a TTY object, the input decoder and the escape sequences.
---Positions count from 1 (Q25): columns and rows, the cursor, mouse reports.
---@class TtyModule
---@field ReadStream tty.ReadStream The input stream of a TTY (`process.stdin` on one).
---@field WriteStream tty.WriteStream The output streams of a TTY (`process.stdout` / `stderr` on one).
---@field TTY tty.TTY The class of TTYs.
---@field CSI table The escape sequences a TTY understands (`CSI.cursorTo(x, y)`, `CSI.color(fg, bg)`, `CSI.mouse(on)`, …).
---@field Key table<string, string> The physical keys (`event.code`): `Key.ARROW_UP`, `Key.KEY_A`, …
---@field InputType table<string, string> The kinds of input (`input.type`): `KEY_DOWN`, `KEY_UP`, `MOUSE`, `PASTE`.
---@field MouseAction table<string, string> What a mouse report says happened: `PRESS`, `RELEASE`, `DRAG`, `MOVE`, `SCROLL`.
---@field MouseButton table<string, string> The mouse buttons: `LEFT`, `MIDDLE`, `RIGHT`.
---@field KeyboardFlag table<string, integer> The flags of the kitty keyboard protocol, for `CSI.pushKeyboardFlags`.
local tty = {}

---A key pressed or released (`"keydown"` / `"keyup"`).
---@class TtyKeyInput
---@field type "keydown"|"keyup"
---@field key string What the key types ("a", "A", "ä"), or its name ("Enter", "ArrowUp", "Shift", "F1", …).
---@field code string The physical key: compare against `tty.Key`.
---@field repeat boolean Whether the key is held and repeats.
---@field ctrlKey boolean
---@field shiftKey boolean
---@field altKey boolean
---@field metaKey boolean
---@field sequence string The characters the terminal sent.

---A mouse report (`"mouse"`), positions from 1.
---@class TtyMouseInput
---@field type "mouse"
---@field action "press"|"release"|"drag"|"move"|"scroll"
---@field button? "left"|"middle"|"right" The button (nil for scroll, move and an X10 release).
---@field direction -1|0|1 For scroll: -1 up, 1 down; otherwise 0.
---@field x integer The column, from 1; with `pixels`, the pixel column (6 pixels per cell). Counts from 1.
---@field y integer The row, from 1; with `pixels`, the pixel row (9 pixels per cell). Counts from 1.
---@field pixels boolean Whether x / y are pixels.
---@field ctrlKey boolean
---@field shiftKey boolean
---@field altKey boolean
---@field metaKey boolean Never reported by terminals; false.
---@field sequence string The characters the terminal sent.

---Pasted text (`"paste"`; with `CSI.bracketedPaste(true)`).
---@class TtyPasteInput
---@field type "paste"
---@field text string The pasted text, line endings as "\r".
---@field sequence string The characters of the bracketed paste.

---How `decodeInput` reads the input.
---@class TtyDecodeOptions
---@field mousePixels? boolean The terminal reports the mouse in pixels.

---Options of a TTY's input stream.
---@class TtyReadStreamOptions
---@field onFlowing? fun(flowing: boolean) Called when event mode starts (true) or stops (false).
---@field accept? fun(): boolean Whether input may reach the listeners now (the TTY's foreground).

---Decode terminal input into keyboard, mouse and paste events, in order (the counterpart of `CSI`).
---@param data string
---@param options? TtyDecodeOptions
---@return (TtyKeyInput|TtyMouseInput|TtyPasteInput)[]
function tty.decodeInput(data, options) end

---Whether `fd` (0, 1, 2: `process.stdin`, `stdout`, `stderr`) is a TTY, not a pipe or a file.
---@param fd integer
---@return boolean
function tty.isatty(fd) end

---What programs read from a TTY: a Lua file (`io.type` gives "file"). `read` and `lines` read it as Lua's files do (a
---line at a time in cooked mode; keys as a terminal traditionally sends them in raw mode), waiting in the calling task
---while the process's other tasks go on (outside a task they block the process). Listeners of "keydown", "keyup",
---"mouse" and "paste" get the decoded input instead: while one is added the stream is in event mode, where `read`
---raises (a misuse). A stream that waits or is in event mode keeps the process alive.
---@class tty.ReadStream
---@field fd integer 0.
---@field isTTY boolean
---@field isRaw boolean Whether the TTY is in raw mode.
local ReadStream = {}

---The input stream of a TTY.
---@param tty TtyHandle
---@param options? TtyReadStreamOptions
---@return tty.ReadStream
function ReadStream.new(tty, options) end

---Read in the formats ("l" a line, "L" with its newline, "n" a number, "a" the rest, a count of bytes; "l" by default):
---nil for the first one that finds nothing (the end of input, Ctrl+D on a TTY), and none after it. Raises in event
---mode.
---@param ... "l"|"L"|"n"|"a"|integer
---@return string|number|nil ...
function ReadStream:read(...) end

---An iterator reading in the formats ("l" by default) until the end of input.
---@param ... "l"|"L"|"n"|"a"|integer
---@return fun(): string|number|nil
function ReadStream:lines(...) end

---A stream has no position: nil and an `ESPIPE` error.
---@param whence? "set"|"cur"|"end"
---@param offset? integer
---@return nil
---@return FsError
function ReadStream:seek(whence, offset) end

---Close the stream: nothing more is read and its listeners go (a pipe ends for its writer too; a TTY's input stays
---the TTY's). True.
---@return true
function ReadStream:close() end

---Add a listener of "keydown", "keyup", "mouse" or "paste" (event mode while one is added).
---@param event "keydown"|"keyup"|"mouse"|"paste"
---@param listener fun(input: TtyKeyInput|TtyMouseInput|TtyPasteInput)
---@return tty.ReadStream self
function ReadStream:on(event, listener) end

---Add a listener for the next event only.
---@param event "keydown"|"keyup"|"mouse"|"paste"
---@param listener fun(input: TtyKeyInput|TtyMouseInput|TtyPasteInput)
---@return tty.ReadStream self
function ReadStream:once(event, listener) end

---Remove a listener; without key listeners `read` works again.
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:off(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? string
---@return tty.ReadStream self
function ReadStream:removeAllListeners(event) end

---Call the listeners of `event` directly.
---@param event string
---@param ... any
---@return boolean
function ReadStream:emit(event, ...) end

---The number of listeners of an event.
---@param event string
---@return integer
function ReadStream:listenerCount(event) end

---Keep the process alive while the stream waits or is in event mode (the default).
---@return tty.ReadStream self
function ReadStream:ref() end

---Let the process end while the stream waits or is in event mode.
---@return tty.ReadStream self
function ReadStream:unref() end

---Drop what was typed but not read yet.
function ReadStream:discard() end

---Switch raw mode on (every key at once, no echo, no line editing) or off.
---@param mode boolean
---@return tty.ReadStream self
function ReadStream:setRawMode(mode) end

---How the terminal reports keys in raw mode: "kitty" (the default: presses, repeats and releases) or "legacy".
---@param protocol "kitty"|"legacy"
---@return tty.ReadStream self
function ReadStream:setKeyboardProtocol(protocol) end

---@return "kitty"|"legacy"
function ReadStream:getKeyboardProtocol() end

---Whether the terminal reports the mouse in pixels.
---@return boolean
function ReadStream:isMousePixels() end

---What programs write to a TTY (`stdout` or `stderr`): a Lua file. "resize" listeners run when the TTY changes its
---size.
---@class tty.WriteStream
---@field fd integer 1 or 2.
---@field isTTY boolean
---@field columns integer The width in characters.
---@field rows integer The height in rows.
local WriteStream = {}

---An output stream of a TTY.
---@param tty TtyHandle
---@param pipe PipeHandle
---@param fd integer
---@return tty.WriteStream
function WriteStream.new(tty, pipe, fd) end

---Write strings and numbers: the stream, for more calls, or nil and the error. When it goes out is `setvbuf`'s.
---@param ... string|number
---@return tty.WriteStream|nil
---@return FsError|nil
function WriteStream:write(...) end

---Send what is buffered: true, or nil and the error.
---@return true|nil
---@return FsError|nil
function WriteStream:flush() end

---How much is buffered before it is sent: "no" (each write, the default), "full" (until `flush` or `close`) or "line"
---(each line). True.
---@param mode "no"|"full"|"line"
---@return true
function WriteStream:setvbuf(mode) end

---A stream has no position: nil and an `ESPIPE` error.
---@param whence? "set"|"cur"|"end"
---@param offset? integer
---@return nil
---@return FsError
function WriteStream:seek(whence, offset) end

---Send what is buffered (JS's `end`, a keyword in Lua): a TTY is not ended by its programs. True, or nil and the
---error.
---@return true|nil
---@return FsError|nil
function WriteStream:close() end

---Move the cursor to column `x`, and row `y` if given (both from 1).
---@param x integer
---@param y? integer
---@return tty.WriteStream self
function WriteStream:cursorTo(x, y) end

---Move the cursor by `dx` columns and `dy` rows.
---@param dx integer
---@param dy integer
---@return tty.WriteStream self
function WriteStream:moveCursor(dx, dy) end

---Clear left of the cursor (-1), right of it (1) or the whole line (0).
---@param dir integer
---@return tty.WriteStream self
function WriteStream:clearLine(dir) end

---Clear from the cursor to the end of the screen.
---@return tty.WriteStream self
function WriteStream:clearScreenDown() end

---`{ columns, rows }`.
---@return integer[]
function WriteStream:getWindowSize() end

---Whether the TTY shows `count` colours (default 16).
---@param count? integer
---@return boolean
function WriteStream:hasColors(count) end

---4 (16 colours) or 1.
---@return integer
function WriteStream:getColorDepth() end

---The colour `index` (0–15) shows on the device, as `{ r, g, b, a }` (0–255, alpha 1), or nil for a virtual TTY.
---@param index integer
---@return { r: integer, g: integer, b: integer, a: number }|nil
function WriteStream:getPaletteColor(index) end

---Whether the device showing this TTY has a display to draw on directly.
---@return boolean
function WriteStream:hasFramebuffer() end

---Take the display of the device showing this TTY for direct drawing.
---@return FramebufferHandle
function WriteStream:openFramebuffer() end

---Add a "resize" listener.
---@param event "resize"
---@param listener fun(stream: tty.WriteStream)
---@return tty.WriteStream self
function WriteStream:on(event, listener) end

---Add a "resize" listener for the next resize only.
---@param event "resize"
---@param listener fun(stream: tty.WriteStream)
---@return tty.WriteStream self
function WriteStream:once(event, listener) end

---Remove a listener.
---@param event "resize"
---@param listener fun(stream: tty.WriteStream)
---@return tty.WriteStream self
function WriteStream:off(event, listener) end

---Remove the "resize" listeners.
---@param event? "resize"
---@return tty.WriteStream self
function WriteStream:removeAllListeners(event) end

---Call the "resize" listeners.
---@param event "resize"
---@param ... any
---@return boolean
function WriteStream:emit(event, ...) end

---The number of "resize" listeners.
---@param event "resize"
---@return integer
function WriteStream:listenerCount(event) end

---A TTY: `stdin` (what programs read; `input` types into it), `stdout` / `stderr` (what programs write; for a virtual
---TTY, `readOutput` / `readErrorOutput` read it).
---@class tty.TTY
---@field stdin tty.ReadStream
---@field stdout tty.WriteStream
---@field stderr tty.WriteStream
---@field handle TtyHandle The native TTY.
---@field columns integer
---@field rows integer
---@field isRaw boolean
local TTY = {}

---A virtual TTY (not shown anywhere), default 51 × 19.
---@param columns? integer
---@param rows? integer
---@param options? TtyReadStreamOptions
---@return tty.TTY
function TTY.new(columns, rows, options) end

---Wrap a native TTY (a console's, a monitor's).
---@param handle TtyHandle
---@param options? TtyReadStreamOptions
---@return tty.TTY
function TTY.from(handle, options) end

---@param mode boolean
---@return tty.TTY self
function TTY:setRawMode(mode) end

---@return boolean
function TTY:isColor() end

---Resize a virtual TTY.
---@param columns integer
---@param rows integer
function TTY:setSize(columns, rows) end

---What programs write to `stdout` (a virtual TTY): blocks until there is some; nil once it ended.
---@return string|nil
function TTY:readOutput() end

---What programs write to `stderr` (a virtual TTY).
---@return string|nil
function TTY:readErrorOutput() end

---Type into the TTY: the text passes its line discipline, as if typed.
---@param text string
function TTY:input(text) end

---The cursor column of the device showing this TTY (from 1), or nil for a virtual one.
---@return integer|nil
function TTY:cursorColumn() end

---@return boolean
function TTY:hasFramebuffer() end

---@return FramebufferHandle
function TTY:openFramebuffer() end

return tty
