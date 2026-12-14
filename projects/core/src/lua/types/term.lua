-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta term

---Term, a drawing and input API over a TTY: it writes escape sequences into the TTY and reads from it, so it works on
---any TTY. Positions count from 1 (the top left is `{ x = 1, y = 1 }`); colours are the TTY's indices 0–15.
---@class TermModule
---@field Term term.Term The class of Terms.
---@field ColorIndex table<string, integer> The 16 colour indices, named after the CC colour each shows by default (`ColorIndex.RED` is 1).
---@field Key table<string, string> The physical keys: compare `event.code` against these.
---@field InputType table<string, string> The kinds of input `readInput` returns.
---@field MouseAction table<string, string> What a mouse report says happened.
---@field MouseButton table<string, string> The mouse buttons.
local term = {}

---The size of a Term in characters.
---@class TermSize
---@field width integer
---@field height integer

---A drawing and input API over a TTY. Colours apply to what is written through this Term only; write() cuts text off
---at the width, print() wraps; the Term keeps track of its cursor itself.
---@class term.Term
---@field tty tty.TTY|nil The TTY this Term draws on, if it was given one (otherwise process.stdin / process.stdout).
local Term = {}

---A Term over `tty`, or without one over the program's process.stdin / process.stdout.
---@param tty? tty.TTY
---@return term.Term
function Term.new(tty) end

---The size print() wraps and write() cuts off at: the TTY's, unless set with setSize.
---@return TermSize
function Term:getSize() end

---Wrap text at `width` and treat `height` as the last row.
---@param width integer
---@param height integer
function Term:setSize(width, height) end

---@return boolean
function Term:isColor() end

---The cursor, from 1.
---@return CursorPosition
function Term:getCursorPos() end

---Move the cursor (from 1).
---@param pos CursorPosition
function Term:setCursorPos(pos) end

---@return boolean
function Term:getCursorBlink() end

---@param blink boolean
function Term:setCursorBlink(blink) end

---@return integer
function Term:getTextColor() end

---The colour index (0–15, see ColorIndex) text is written in.
---@param index integer
function Term:setTextColor(index) end

---@return integer
function Term:getBackgroundColor() end

---The colour index (0–15) behind the text.
---@param index integer
function Term:setBackgroundColor(index) end

---Let colour `index` (0–15) show `color` on the whole TTY until resetPalette (channels 0–255, alpha 0–1; a
---translucent colour is taken over black).
---@param index integer
---@param color { r: integer, g: integer, b: integer, a?: number }
function Term:setPaletteColor(index, color) end

---What colour `index` shows on the device, or nil on a virtual TTY.
---@param index integer
---@return { r: integer, g: integer, b: integer, a: number }|nil
function Term:getPaletteColor(index) end

---Let colour `index` (or, without one, every colour) show its default again.
---@param index? integer
function Term:resetPalette(index) end

---Write text at the cursor in this Term's colours, cut off at the right edge (never wraps); "\n" starts a new row.
---@param text string
function Term:write(text) end

---Write text and start a new row, wrapping at the width (scrolling at the bottom).
---@param text? string
function Term:print(text) end

---Write `text` with one colour per character (blit digits "0" … "f"), without wrapping.
---@param text string
---@param textColor string
---@param backgroundColor string
function Term:blit(text, textColor, backgroundColor) end

---Clear the whole TTY in the background colour (the cursor stays).
function Term:clear() end

---Clear the cursor's row in the background colour (the cursor stays).
function Term:clearLine() end

---Scroll the contents up by `n` rows (down if negative).
---@param n integer
function Term:scroll(n) end

---Print lists of words in columns as wide as the longest word (like ls): each list starts on a new row; a colour index
---in between switches the text colour for the lists after it (restored afterwards).
---@param ... string[]|integer
function Term:tabulate(...) end

---Print text a screen at a time, asking to "Press any key to continue" after each; false if q was pressed or the
---input ended.
---@param text string
---@return boolean
function Term:page(text) end

---Wait for the next input: a keyboard event, a mouse event (after `CSI.mouse(true)`; positions from 1) or a paste,
---or nil at the end of input.
---@return TtyKeyInput|TtyMouseInput|TtyPasteInput|nil
function Term:readInput() end

---Wait for a key press (a "keydown" event), or nil at the end of input. Releases and mouse reports are skipped.
---@return TtyKeyInput|nil
function Term:readKey() end

---Wait for one character of input, or nil at the end of input.
---@return string|nil
function Term:readChar() end

---Wait for a line of input (without its line ending), or nil at the end of input.
---@return string|nil
function Term:readLine() end

return term
