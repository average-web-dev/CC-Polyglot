-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `internal/csi`: the escape sequences the ROM writes to a TTY (internal/csi.ts in Lua), public as `tty.CSI`.
--- Positions count from 1 (Q25): `CSI.cursorTo(1, 1)` is the top left.

local validators = require("internal/validators")

local ESC = "\27"

local function int(n)
    return n >= 0 and math.floor(n) or math.ceil(n)
end

local CSI = {
    --- Show the (blinking) cursor.
    showCursor = ESC .. "[?25h",
    --- Hide the cursor.
    hideCursor = ESC .. "[?25l",
    --- Clear the whole screen (the cursor stays).
    clearScreen = ESC .. "[2J",
    --- Empty the scrollback (the rows that scrolled off the top); the screen stays.
    clearScrollback = ESC .. "[3J",
    --- Move the cursor to the top left.
    home = ESC .. "[H",
    --- Back to the default colours.
    reset = ESC .. "[0m",
    --- Ring the bell (BEL; the OS plays it on a speaker).
    bell = "\7",
    --- Clear from the cursor to the end of the screen.
    clearScreenDown = ESC .. "[0J",
}

--- Select graphic rendition: SGR parameters such as 1 (bold), 31 (red text) or 39 (default text colour).
function CSI.sgr(...)
    local params = table.pack(...)
    local parts = {}
    for i = 1, params.n do parts[i] = tostring(params[i]) end
    return ESC .. "[" .. table.concat(parts, ";") .. "m"
end

--- Select colours by their index (0–15, as on a Linux terminal): text, and optionally background.
function CSI.color(fg, bg)
    validators.validateInteger(fg, "fg", 0, 15)
    local out = ESC .. "[38;5;" .. fg
    if bg ~= nil then
        validators.validateInteger(bg, "bg", 0, 15)
        out = out .. ";48;5;" .. bg
    end
    return out .. "m"
end

--- Let colour `index` (0–15) show `color` on this TTY only, until resetPalette() (xterm's OSC 4). `color` has the
--- channels `r`, `g`, `b` (0–255) and optionally `a` (0–1; a translucent colour is taken over black).
function CSI.setPaletteColor(index, color)
    validators.validateInteger(index, "index", 0, 15)
    validators.validateTable(color, "color")
    local alpha = color.a or 1
    local function hex(channel)
        validators.validateNumber(channel, "color")
        return string.format("%02x", math.max(0, math.min(255, math.floor(channel * alpha))))
    end
    return ESC .. "]4;" .. index .. ";rgb:" .. hex(color.r) .. "/" .. hex(color.g) .. "/" .. hex(color.b) .. ESC .. "\\"
end

--- Let colour `index` (or, without one, every colour) show its default again (xterm's OSC 104).
function CSI.resetPalette(index)
    if index == nil then return ESC .. "]104" .. ESC .. "\\" end
    validators.validateInteger(index, "index", 0, 15)
    return ESC .. "]104;" .. index .. ESC .. "\\"
end

--- Scroll the contents up by `n` rows (down if negative).
function CSI.scroll(n)
    n = int(n)
    if n > 0 then return ESC .. "[" .. n .. "S" elseif n < 0 then return ESC .. "[" .. -n .. "T" end
    return ""
end

--- Limit scrolling to rows `top` to `bottom` (from 1, inclusive; DECSTBM); without arguments, the whole screen. Either
--- way the cursor goes to the top left.
function CSI.scrollRegion(top, bottom)
    if top == nil or bottom == nil then return ESC .. "[r" end
    return ESC .. "[" .. int(top) .. ";" .. int(bottom) .. "r"
end

--- Insert `n` blank rows at the cursor's row (IL).
function CSI.insertLines(n)
    n = int(n)
    return n > 0 and ESC .. "[" .. n .. "L" or ""
end

--- Delete `n` rows at the cursor's row (DL).
function CSI.deleteLines(n)
    n = int(n)
    return n > 0 and ESC .. "[" .. n .. "M" or ""
end

--- Write `text` with one text and one background colour (blit digits) per character, without wrapping.
function CSI.blit(text, fg, bg)
    return ESC .. "Pcc-blit;" .. fg .. ";" .. bg .. ";" .. text .. ESC .. "\\"
end

--- Ask for pasted text bracketed (a "paste" event instead of typed text), or stop it.
function CSI.bracketedPaste(on)
    return on and ESC .. "[?2004h" or ESC .. "[?2004l"
end

--- Show the alternate screen (a cleared one, as full-screen programs use), or the normal screen again as it was.
function CSI.alternateScreen(on)
    return on and ESC .. "[?1049h" or ESC .. "[?1049l"
end

--- Let the mouse wheel send cursor up / down keys on the alternate screen while no program asked for the mouse.
function CSI.alternateScroll(on)
    return on and ESC .. "[?1007h" or ESC .. "[?1007l"
end

--- Ask for mouse reports in stdin (SGR: presses, releases, drags), or stop them. `options.pixels`: in pixels (6 × 9
--- per cell); `options.move`: also moves without a button.
function CSI.mouse(on, options)
    if not on then return ESC .. "[?1002;1003;1006;1016l" end
    options = options or {}
    local tracking = options.move == true and 1003 or 1002
    if options.pixels == true then return ESC .. "[?" .. tracking .. ";1006;1016h" end
    return ESC .. "[?" .. tracking .. ";1006h"
end

--- Ask for the kitty keyboard protocol with these flags (`tty.KeyboardFlag`, added up); popKeyboardFlags() undoes it.
function CSI.pushKeyboardFlags(flags)
    validators.validateInteger(flags, "flags", 0, 31)
    return ESC .. "[>" .. flags .. "u"
end

--- Undo the last `n` (default 1) pushKeyboardFlags.
function CSI.popKeyboardFlags(n)
    n = n or 1
    validators.validateInteger(n, "n", 1)
    return ESC .. "[<" .. n .. "u"
end

--- Move the cursor to column `x` (from 1), and row `y` (from 1) if given.
function CSI.cursorTo(x, y)
    if type(y) ~= "number" then return ESC .. "[" .. int(x) .. "G" end
    return ESC .. "[" .. int(y) .. ";" .. int(x) .. "H"
end

--- Move the cursor by `dx` columns and `dy` rows.
function CSI.moveCursor(dx, dy)
    local data = ""
    if dx < 0 then data = data .. ESC .. "[" .. -dx .. "D" elseif dx > 0 then data = data .. ESC .. "[" .. dx .. "C" end
    if dy < 0 then data = data .. ESC .. "[" .. -dy .. "A" elseif dy > 0 then data = data .. ESC .. "[" .. dy .. "B" end
    return data
end

--- Clear the line: left of the cursor (dir < 0), right of it (dir > 0) or all of it (0).
function CSI.clearLine(dir)
    if dir < 0 then return ESC .. "[1K" elseif dir > 0 then return ESC .. "[0K" end
    return ESC .. "[2K"
end

return CSI
