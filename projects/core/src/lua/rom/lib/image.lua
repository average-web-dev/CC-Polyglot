-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `image` (20.L L6h): pixels, lines, boxes and images on a Term, Lua's form of JS's `image` after CC's `paintutils`
--- and `nft`. Positions count from 1, colours are the TTY's indices 0–15 (`term.ColorIndex`); unlike `paintutils`
--- the Term to draw on comes first. Drawing writes blit rows, so the Term's cursor and colours stay as they were, and
--- cells outside the Term are skipped.
---
--- ```lua
--- local t = term.Term.new()
--- image.drawLine(t, 1, 1, 10, 4, term.ColorIndex.RED)
--- image.drawImage(t, assert(image.loadImage("/logo.nfp")), 3, 2)
--- ```

local errors = require("internal/errors")
local validators = require("internal/validators")
local fs = require("fs")

local image = {}

local HEX = "0123456789abcdef"

--- The blit digit of a colour index: blit digit d is colour index 15 - d (`0` white … `f` black).
function image.blitDigit(color)
    validators.validateInteger(color, "color", 0, 15)
    local at = 16 - color
    return HEX:sub(at, at)
end

-- ── Images ───────────────────────────────────────────────────────────────────────

--- Read .nfp text (`paintutils.parseImage`): a row per line, one blit digit per pixel. A pixel that is no digit is
--- transparent: `false` (a Lua table cannot hold nil).
function image.parseImage(text)
    validators.validateString(text, "text")
    local rows = {}
    for line in (text:gsub("\r\n", "\n"):gsub("\n$", "") .. "\n"):gmatch("([^\n]*)\n") do
        local row = {}
        for i = 1, #line do
            local digit = HEX:find(line:sub(i, i):lower(), 1, true)
            row[i] = digit ~= nil and 16 - digit or false
        end
        rows[#rows + 1] = row
    end
    if text == "" then rows = {} end
    return rows
end

local function load(path, parse)
    validators.validateString(path, "path")
    local ok, text = pcall(fs.readFileSync, path, "utf8")
    if not ok then return nil, text end
    return parse(text)
end

--- Read an .nfp file (`paintutils.loadImage`); nil and the error when it cannot be read.
function image.loadImage(path) return load(path, image.parseImage) end

--- Read .nft text (`nft.parse`): coloured text, a row `{ text, foreground, background }` per line with one blit digit
--- per character. `\31<digit>` sets the text colour, `\30<digit>` the background; each line starts white on black.
function image.parseNft(text)
    validators.validateString(text, "text")
    local rows = {}
    local chars, fgs, bgs = {}, {}, {}
    local fg, bg = "0", "f"
    local i, n = 1, #text
    local function finish()
        rows[#rows + 1] = { text = table.concat(chars), foreground = table.concat(fgs), background = table.concat(bgs) }
        chars, fgs, bgs = {}, {}, {}
        fg, bg = "0", "f"
    end
    while i <= n do
        local ch = text:sub(i, i)
        if ch == "\31" and i < n then
            i = i + 1
            fg = text:sub(i, i)
        elseif ch == "\30" and i < n then
            i = i + 1
            bg = text:sub(i, i)
        elseif ch == "\n" then
            finish()
        elseif ch ~= "\r" then
            chars[#chars + 1], fgs[#fgs + 1], bgs[#bgs + 1] = ch, fg, bg
        end
        i = i + 1
    end
    if #chars > 0 then finish() end
    return rows
end

--- Read an .nft file (`nft.load`); nil and the error when it cannot be read.
function image.loadNft(path) return load(path, image.parseNft) end

-- ── Drawing ──────────────────────────────────────────────────────────────────────

local function validateTerm(t, level)
    if type(t) ~= "table" or type(t.blit) ~= "function" or type(t.getSize) ~= "function" then
        errors.raise(errors.invalidArgType("term", "Term", t, level + 1))
    end
end

local function coordinate(value, name)
    validators.validateNumber(value, name)
    return math.floor(value)
end

--- Draw on a Term and put its cursor back: `draw` gets `run(x, y, text, fg, bg)`, which writes a blit run clipped to
--- the Term. The drawing reaches the terminal as one write.
local function drawing(t, draw)
    local size = t:getSize()
    local cursor = t:getCursorPos()
    local buffer = {}
    local out = rawget(t, "_out")
    t._out = function(_, data) buffer[#buffer + 1] = data end
    local ok, err = pcall(draw, function(x, y, text, fg, bg)
        if y < 1 or y > size.height then return end
        local first, last = math.max(1, 2 - x), math.min(#text, size.width - x + 1)
        if first > last then return end
        t:setCursorPos({ x = x + first - 1, y = y })
        t:blit(text:sub(first, last), fg:sub(first, last), bg:sub(first, last))
    end)
    t:setCursorPos(cursor)
    t._out = out
    if #buffer > 0 then t:_out(table.concat(buffer)) end
    if not ok then error(err, 0) end
end

local function solid(color, length)
    local digit = image.blitDigit(color)
    return (" "):rep(length), digit:rep(length), digit:rep(length)
end

--- Colour one cell (`paintutils.drawPixel`).
function image.drawPixel(t, x, y, color)
    validateTerm(t, 2)
    x, y = coordinate(x, "x"), coordinate(y, "y")
    local text, fg, bg = solid(color, 1)
    drawing(t, function(run) run(x, y, text, fg, bg) end)
end

--- A straight line from (x1, y1) to (x2, y2), both included (`paintutils.drawLine`).
function image.drawLine(t, x1, y1, x2, y2, color)
    validateTerm(t, 2)
    x1, y1, x2, y2 = coordinate(x1, "x1"), coordinate(y1, "y1"), coordinate(x2, "x2"), coordinate(y2, "y2")
    local text, fg, bg = solid(color, 1)
    drawing(t, function(run)
        -- Bresenham, as paintutils.drawLine.
        local dx, dy = math.abs(x2 - x1), -math.abs(y2 - y1)
        local sx, sy = x1 < x2 and 1 or -1, y1 < y2 and 1 or -1
        local err = dx + dy
        local x, y = x1, y1
        while true do
            run(x, y, text, fg, bg)
            if x == x2 and y == y2 then break end
            local e2 = 2 * err
            if e2 >= dy then err, x = err + dy, x + sx end
            if e2 <= dx then err, y = err + dx, y + sy end
        end
    end)
end

local function corners(x1, y1, x2, y2)
    x1, y1, x2, y2 = coordinate(x1, "x1"), coordinate(y1, "y1"), coordinate(x2, "x2"), coordinate(y2, "y2")
    return math.min(x1, x2), math.min(y1, y2), math.max(x1, x2), math.max(y1, y2)
end

--- The outline of the box with the corners (x1, y1) and (x2, y2) (`paintutils.drawBox`).
function image.drawBox(t, x1, y1, x2, y2, color)
    validateTerm(t, 2)
    local left, top, right, bottom = corners(x1, y1, x2, y2)
    local rowText, rowFg, rowBg = solid(color, right - left + 1)
    local text, fg, bg = solid(color, 1)
    drawing(t, function(run)
        run(left, top, rowText, rowFg, rowBg)
        for y = top + 1, bottom - 1 do
            run(left, y, text, fg, bg)
            if right ~= left then run(right, y, text, fg, bg) end
        end
        if bottom ~= top then run(left, bottom, rowText, rowFg, rowBg) end
    end)
end

--- The box with the corners (x1, y1) and (x2, y2), filled (`paintutils.drawFilledBox`).
function image.drawFilledBox(t, x1, y1, x2, y2, color)
    validateTerm(t, 2)
    local left, top, right, bottom = corners(x1, y1, x2, y2)
    local text, fg, bg = solid(color, right - left + 1)
    drawing(t, function(run)
        for y = top, bottom do run(left, y, text, fg, bg) end
    end)
end

--- The highest index of a row (a pixel row may have holes where nil stands for a transparent pixel).
local function rowLength(row)
    local n = #row
    for key in pairs(row) do
        if type(key) == "number" and key > n then n = key end
    end
    return n
end

--- A pixel image (`parseImage`) or a text image (`parseNft`) with its top left corner at (x, y)
--- (`paintutils.drawImage`, `nft.draw`). Transparent pixels (false or nil) keep what is there.
function image.drawImage(t, img, x, y)
    validateTerm(t, 2)
    validators.validateTable(img, "image")
    x, y = coordinate(x, "x"), coordinate(y, "y")
    drawing(t, function(run)
        for j = 1, rowLength(img) do
            local row = img[j]
            if type(row) == "table" and type(row.text) == "string" then
                run(x, y + j - 1, row.text, row.foreground, row.background)
            elseif type(row) == "table" then
                -- A pixel row: one run per stretch of opaque pixels.
                local length, i = rowLength(row), 1
                while i <= length do
                    if row[i] then
                        local start, digits = i, {}
                        while i <= length and row[i] do
                            digits[#digits + 1] = image.blitDigit(row[i])
                            i = i + 1
                        end
                        local text = table.concat(digits)
                        run(x + start - 1, y + j - 1, (" "):rep(#text), text, text)
                    else
                        i = i + 1
                    end
                end
            end
        end
    end)
end

return image
