-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `term`: Term, a drawing and input API over a TTY (term.ts in Lua). A Term writes escape sequences into its TTY and
--- reads from it, so it works on any TTY: a console of the screen, a monitor, a virtual TTY. Positions count from 1
--- (Q25): the top left is { x = 1, y = 1 }. Colours are the TTY's indices 0–15 (`ColorIndex`), as in JS; a Term's
--- colours apply to what it writes only. write() cuts text off at the width, print() wraps; the Term keeps track of
--- its cursor itself.

local keys = require("internal/keys")
local CSI = require("internal/csi")
local errors = require("internal/errors")
local color = require("color")
local validators = require("internal/validators")
local system = require("internal/system")

local term = {}

term.Key, term.InputType, term.MouseAction, term.MouseButton = keys.Key, keys.InputType, keys.MouseAction, keys.MouseButton

--- The 16 colour indices of a TTY, named after the CC colour each shows by default.
term.ColorIndex = {
    BLACK = 0, RED = 1, GREEN = 2, BROWN = 3, BLUE = 4, PURPLE = 5, CYAN = 6, LIGHT_GRAY = 7, LIGHT_GREY = 7,
    GRAY = 8, GREY = 8, PINK = 9, LIME = 10, YELLOW = 11, LIGHT_BLUE = 12, MAGENTA = 13, ORANGE = 14, WHITE = 15,
}
local WHITE, BLACK, LIGHT_GRAY = 15, 0, 7
local DEFAULT_WIDTH, DEFAULT_HEIGHT = 51, 19

--- How many ticks a reader waits for the rest of a sequence the input ended in.
local SEQUENCE_TIMEOUT_TICKS = 1

local Term = {}
Term.__index = Term
term.Term = Term

--- A Term over `tty` (a `tty.TTY`), or without one over the program's process.stdin / process.stdout.
function Term.new(tty)
    return setmetatable({
        tty = tty,
        _input = tty ~= nil and tty.stdin or process.stdin,
        _output = tty ~= nil and tty.stdout or process.stdout,
        _x = 1, _y = 1, _size = nil, _fg = WHITE, _bg = BLACK, _blink = false,
        _text = "",
    }, Term)
end

function Term:_out(data) self._output:write(data) end

-- ── Size ─────────────────────────────────────────────────────────────────────────

--- The size print() wraps and write() cuts off at: the TTY's, unless set with setSize.
function Term:getSize()
    if self._size ~= nil then return { width = self._size.width, height = self._size.height } end
    -- A pipe or a file has no size: a screen's.
    return { width = self._output.columns or DEFAULT_WIDTH, height = self._output.rows or DEFAULT_HEIGHT }
end

--- Wrap text at `width` and treat `height` as the last row.
function Term:setSize(width, height)
    validators.validateNumber(width, "width")
    validators.validateNumber(height, "height")
    if width < 1 then errors.raise(errors.outOfRange("width", ">= 1", width, 2)) end
    if height < 1 then errors.raise(errors.outOfRange("height", ">= 1", height, 2)) end
    self._size = { width = math.floor(width), height = math.floor(height) }
end

function Term:isColor() return self._output.hasColors ~= nil and self._output:hasColors(16) end

-- ── Cursor ───────────────────────────────────────────────────────────────────────

--- The cursor, from 1.
function Term:getCursorPos() return { x = self._x, y = self._y } end

function Term:setCursorPos(pos)
    validators.validateTable(pos, "pos")
    self._x, self._y = math.floor(pos.x), math.floor(pos.y)
    self:_out(CSI.cursorTo(self._x, self._y))
end

function Term:getCursorBlink() return self._blink end

function Term:setCursorBlink(blink)
    self._blink = not not blink
    self:_out(self._blink and CSI.showCursor or CSI.hideCursor)
end

-- ── Colours ──────────────────────────────────────────────────────────────────────

function Term:getTextColor() return self._fg end

--- The colour index (0–15) text is written in.
function Term:setTextColor(index)
    validators.validateInteger(index, "index", 0, 15)
    self._fg = index
end

function Term:getBackgroundColor() return self._bg end

--- The colour index (0–15) behind the text.
function Term:setBackgroundColor(index)
    validators.validateInteger(index, "index", 0, 15)
    self._bg = index
end

function Term:_colors()
    if self._fg == WHITE and self._bg == BLACK then return "" end
    return CSI.color(self._fg, self._bg)
end

-- ── Palette ──────────────────────────────────────────────────────────────────────

--- Let colour `index` show `value` (anything `color.from` takes: a colour, `"#rrggbb"`, `0xRRGGBB`, `{ r, g, b, a? }`)
--- on the whole TTY.
function Term:setPaletteColor(index, value)
    local c, err = color.from(value)
    if c == nil then errors.raise(err) end
    self:_out(CSI.setPaletteColor(index, c))
end

--- What colour `index` shows on the device (a `color`), or nil on a virtual TTY.
function Term:getPaletteColor(index)
    validators.validateInteger(index, "index", 0, 15)
    if self._output.getPaletteColor == nil then return nil end -- a pipe or a file
    local c = self._output:getPaletteColor(index)
    return c and color.from(c)
end

--- Let colour `index` (or every colour) show its default again.
function Term:resetPalette(index)
    self:_out(CSI.resetPalette(index))
end

-- ── Drawing ──────────────────────────────────────────────────────────────────────

function Term:_newLine(out)
    out[#out + 1] = "\r\n"
    self._x = 1
    if self._y < self:getSize().height then self._y = self._y + 1 end
end

function Term:_emit(text, wrap)
    local width = self:getSize().width
    local out = {}
    local colors = self:_colors()
    if colors ~= "" then out[1] = colors end
    local run = {}
    local function flush()
        if #run > 0 then
            out[#out + 1] = table.concat(run)
            run = {}
        end
    end
    for i = 1, #text do
        local ch = text:sub(i, i)
        local code = ch:byte()
        if ch == "\n" then
            flush()
            self:_newLine(out)
        elseif ch == "\r" then
            flush()
            out[#out + 1] = "\r"
            self._x = 1
        else
            if self._x > width and wrap then
                flush()
                self:_newLine(out)
            end
            if ch == "\t" then
                local spaces = 8 - ((self._x - 1) % 8)
                local room = width - self._x + 1
                run[#run + 1] = string.rep(" ", math.max(0, math.min(spaces, room)))
                self._x = self._x + (wrap and math.min(spaces, room) or spaces)
            elseif code >= 0x20 and code ~= 0x7f then
                if self._x <= width then run[#run + 1] = ch end
                self._x = self._x + 1
            end
        end
    end
    flush()
    if colors ~= "" then out[#out + 1] = CSI.reset end
    self:_out(table.concat(out))
end

--- Write text at the cursor in this Term's colours, cut off at the right edge; "\n" starts a new row.
function Term:write(text)
    self:_emit(tostring(text), false)
end

--- Write text and start a new row, wrapping at the width (scrolling at the bottom).
function Term:print(text)
    self:_emit(tostring(text or "") .. "\n", true)
end

--- Write `text` with one colour per character: blit digits ("0" white … "f" black) as long as the text.
function Term:blit(text, textColor, backgroundColor)
    validators.validateString(text, "text")
    for _, entry in ipairs({ { "textColor", textColor }, { "backgroundColor", backgroundColor } }) do
        local name, colors = entry[1], entry[2]
        validators.validateString(colors, name)
        if #colors ~= #text then
            errors.raise(errors.invalidArgValue(name, colors, "must be as long as the text", 2))
        end
        if colors:find("[^0-9a-fA-F]") then
            errors.raise(errors.invalidArgValue(name, colors, "must be blit digits (0-9, a-f)", 2))
        end
    end
    self:_out(CSI.blit(text, textColor, backgroundColor))
    self._x = self._x + #text
end

function Term:_painted(sequence)
    local colors = self:_colors()
    self:_out(colors == "" and sequence or colors .. sequence .. CSI.reset)
end

--- Clear the whole TTY in the background colour (the cursor stays).
function Term:clear() self:_painted(CSI.clearScreen) end

--- Clear the cursor's row in the background colour (the cursor stays).
function Term:clearLine() self:_painted(CSI.clearLine(0)) end

--- Scroll the contents up by `n` rows (down if negative).
function Term:scroll(n)
    local sequence = CSI.scroll(n)
    if sequence ~= "" then self:_out(sequence) end
end

-- ── Text layout ──────────────────────────────────────────────────────────────────

--- Print lists of words in columns as wide as the longest word (like ls); a colour index between them switches the
--- text colour for the lists after it.
function Term:tabulate(...)
    local groups = table.pack(...)
    local width = self:getSize().width
    local longest = 0
    for i = 1, groups.n do
        local group = groups[i]
        if type(group) == "number" then
            validators.validateInteger(group, "color", 0, 15)
        elseif type(group) == "table" then
            for _, item in ipairs(group) do
                validators.validateString(item, "item")
                longest = math.max(longest, #item)
            end
        else
            errors.raise(errors.invalidArgType("groups", { "table", "number" }, group, 2))
        end
    end
    local column = math.max(width / 8, longest + 1)
    local columns = math.max(1, math.floor(width / column))
    local saved = self._fg
    if self._output._cork ~= nil then self._output:_cork() end
    local ok, err = pcall(function()
        for i = 1, groups.n do
            local group = groups[i]
            if type(group) == "number" then
                self._fg = group
            else
                for start = 1, #group, columns do
                    local line = ""
                    for j = 0, columns - 1 do
                        local item = group[start + j]
                        if item == nil then break end
                        local at = math.floor(j * column)
                        if #line < at then line = line .. string.rep(" ", at - #line) end
                        line = line .. item
                    end
                    self:write(line .. "\n")
                end
            end
        end
    end)
    self._fg = saved
    if self._output._uncork ~= nil then self._output:_uncork() end
    if not ok then error(err, 0) end
end

--- Print text a screen at a time, asking to "Press any key to continue" after each; false if q was pressed or the
--- input ended.
function Term:page(text)
    validators.validateString(text, "text")
    local size = self:getSize()
    local rows = 0
    for line in (text .. "\n"):gmatch("(.-)\n") do
        local chunks = {}
        for i = 1, #line, size.width do chunks[#chunks + 1] = line:sub(i, i + size.width - 1) end
        if #chunks == 0 then chunks[1] = "" end
        for _, chunk in ipairs(chunks) do
            if rows >= size.height - 1 then
                if not self:_waitForMore() then return false end
                rows = 0
            end
            self:print(chunk)
            rows = rows + 1
        end
    end
    return true
end

function Term:_waitForMore()
    local saved = self._fg
    self._fg = LIGHT_GRAY
    self:write("Press any key to continue")
    self._fg = saved
    local raw = self._input.isRaw
    if not raw then self._input:setRawMode(true) end
    local ok, key = pcall(self.readKey, self)
    if not raw then self._input:setRawMode(false) end
    if not ok then error(key, 0) end
    self:write("\r")
    self:clearLine()
    return key ~= nil and key.key ~= "q" and key.key ~= "Q"
end

-- ── Input ────────────────────────────────────────────────────────────────────────

function Term:_fill()
    local data = self._input:_readRaw()
    if data == nil then return false end
    self._text = self._text .. data
    return true
end

--- Where keys may arrive in pieces, wait for the rest of a sequence the buffered input starts with: a paste until
--- its end, another one until nothing came for a tick.
function Term:_completeSequence()
    local input = self._input
    if input.mayArriveSplit == nil or not input:mayArriveSplit() then return end
    local waited = false
    local kind = keys.incomplete(self._text)
    while kind ~= nil do
        local more
        if kind == "paste" then more = input:_readRaw() else more = input:_tryReadRaw() end
        if more == nil then return end
        if more ~= "" then
            self._text = self._text .. more
            waited = false
        elseif waited then
            return
        else
            system.sleep(SEQUENCE_TIMEOUT_TICKS)
            waited = true
        end
        kind = keys.incomplete(self._text)
    end
end

function Term:_textOnly()
    self._text = keys.toLegacy(keys.stripMouse(self._text))
end

--- Wait for the next input: a keyboard event ("keydown" / "keyup"), a mouse event (after CSI.mouse(true); positions
--- from 1) or a paste (after CSI.bracketedPaste(true)); nil at the end of input.
function Term:readInput()
    while #self._text == 0 do
        if not self:_fill() then return nil end
    end
    self:_completeSequence()
    local mousePixels = keys.hasSgrMouse(self._text) and self._input:isMousePixels()
    local input, length = keys.decodeFirst(self._text, { mousePixels = mousePixels })
    self._text = self._text:sub(length + 1)
    return input
end

--- Wait for a key press (a "keydown" event), or nil at the end of input. Releases and mouse reports are skipped.
function Term:readKey()
    while true do
        local input = self:readInput()
        if input == nil then return nil end
        if input.type == keys.InputType.KEY_DOWN then return input end
    end
end

--- Wait for one character of input, or nil at the end of input. Mouse reports are skipped.
function Term:readChar()
    self:_textOnly()
    while #self._text == 0 do
        if not self:_fill() then return nil end
        self:_textOnly()
    end
    local ch = self._text:sub(1, 1)
    self._text = self._text:sub(2)
    return ch
end

--- Wait for a line of input (without its line ending), or nil at the end of input. Mouse reports are skipped.
function Term:readLine()
    while true do
        self:_textOnly()
        local from, to = self._text:find("\r?\n")
        local cr = self._text:find("\r", 1, true)
        if cr ~= nil and (from == nil or cr < from) then from, to = cr, cr end
        if from ~= nil then
            local line = self._text:sub(1, from - 1)
            self._text = self._text:sub(to + 1)
            return line
        end
        if not self:_fill() then
            if self._text == "" then return nil end
            local line = self._text
            self._text = ""
            return line
        end
    end
end

return term
