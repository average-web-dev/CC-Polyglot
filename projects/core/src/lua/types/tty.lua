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
---@field onFlowing? fun(flowing: boolean) Called when the stream starts (true) or stops (false) flowing.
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

---What programs read from a TTY. Listeners of "data" (a line in cooked mode, what was typed in raw mode, keys as a
---terminal traditionally sends them), "keydown" / "keyup" / "mouse" / "paste" (decoded input) and "end" (Ctrl+D) start
---the flow; a flowing stream keeps the process alive.
---@class tty.ReadStream
---@field fd integer 0.
---@field isTTY boolean
---@field readable boolean
---@field readableFlowing boolean|nil nil until someone reads, true while flowing, false once paused.
---@field isRaw boolean Whether the TTY is in raw mode.
local ReadStream = {}

---The input stream of a TTY.
---@param tty TtyHandle
---@param options? TtyReadStreamOptions
---@return tty.ReadStream
function ReadStream.new(tty, options) end

---Add a listener.
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:on(event, listener) end

---Add a listener (`on`).
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:addListener(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:off(event, listener) end

---Remove a listener (`off`).
---@param event string
---@param listener fun(...: any)
---@return tty.ReadStream self
function ReadStream:removeListener(event, listener) end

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

---Stop the flow ("pause").
---@return tty.ReadStream self
function ReadStream:pause() end

---Start the flow again ("resume").
---@return tty.ReadStream self
function ReadStream:resume() end

---Whether the stream was paused.
---@return boolean
function ReadStream:isPaused() end

---Set `readableFlowing` directly.
---@param value boolean|nil
function ReadStream:setFlowing(value) end

---Input is text already: nothing to do.
---@param encoding? string
---@return tty.ReadStream self
function ReadStream:setEncoding(encoding) end

---Keep the process alive while the stream flows (the default).
---@return tty.ReadStream self
function ReadStream:ref() end

---Let the process end while the stream flows.
---@return tty.ReadStream self
function ReadStream:unref() end

---Wait until input is available and return it (a line in cooked mode, what was typed in raw mode), or nil at the end
---of input. Blocks the process.
---@return string|nil
function ReadStream:readSync() end

---Like `readSync`, keys as the terminal reported them (kitty sequences included).
---@return string|nil
function ReadStream:readRawSync() end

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

---What programs write to a TTY (`stdout` or `stderr`). "resize" listeners run when the TTY changes its size.
---@class tty.WriteStream
---@field fd integer 1 or 2.
---@field isTTY boolean
---@field writable boolean
---@field writableCorked integer How many `cork` calls are not undone by `uncork` yet.
---@field columns integer The width in characters.
---@field rows integer The height in rows.
local WriteStream = {}

---An output stream of a TTY.
---@param tty TtyHandle
---@param pipe PipeHandle
---@param fd integer
---@return tty.WriteStream
function WriteStream.new(tty, pipe, fd) end

---Write a string; `callback(err)` runs after it. False: wait for "drain" before writing more.
---@param chunk string
---@param callback? fun(err: table|nil)
---@return boolean
function WriteStream:write(chunk, callback) end

---Write `chunk` (if given) and call `callback`: a TTY is not ended by its programs.
---@param chunk? string
---@param callback? fun()
---@return tty.WriteStream self
function WriteStream:close(chunk, callback) end

---Keep the following writes until `uncork`, then send them as one (corks nest).
function WriteStream:cork() end

function WriteStream:uncork() end

---Move the cursor to column `x`, and row `y` if given (both from 1).
---@param x integer
---@param y? integer
---@param callback? fun()
---@return boolean
function WriteStream:cursorTo(x, y, callback) end

---Move the cursor by `dx` columns and `dy` rows.
---@param dx integer
---@param dy integer
---@param callback? fun()
---@return boolean
function WriteStream:moveCursor(dx, dy, callback) end

---Clear left of the cursor (-1), right of it (1) or the whole line (0).
---@param dir integer
---@param callback? fun()
---@return boolean
function WriteStream:clearLine(dir, callback) end

---Clear from the cursor to the end of the screen.
---@param callback? fun()
---@return boolean
function WriteStream:clearScreenDown(callback) end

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

---Add a listener ("resize", "drain", "error", …).
---@param event string
---@param listener fun(...: any)
---@return tty.WriteStream self
function WriteStream:on(event, listener) end

---Add a listener (`on`).
---@param event string
---@param listener fun(...: any)
---@return tty.WriteStream self
function WriteStream:addListener(event, listener) end

---Add a listener for the next event only.
---@param event string
---@param listener fun(...: any)
---@return tty.WriteStream self
function WriteStream:once(event, listener) end

---Remove a listener.
---@param event string
---@param listener fun(...: any)
---@return tty.WriteStream self
function WriteStream:off(event, listener) end

---Remove a listener (`off`).
---@param event string
---@param listener fun(...: any)
---@return tty.WriteStream self
function WriteStream:removeListener(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? string
---@return tty.WriteStream self
function WriteStream:removeAllListeners(event) end

---Call the listeners of `event`.
---@param event string
---@param ... any
---@return boolean
function WriteStream:emit(event, ...) end

---The number of listeners of an event.
---@param event string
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
