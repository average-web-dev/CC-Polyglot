-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `canvas` (20.L L6h): pixel graphics on a display through its framebuffer, Lua's form of JS's `Canvas` after LÖVE's
--- `love.graphics` (a drawing colour and line width set beforehand, shapes in "fill" or "line" mode) and `ImageData`
--- (`getPixel`, `setPixel`, `mapPixel`). A display shows `CHAR_WIDTH` × `CHAR_HEIGHT` pixels per character cell (a
--- computer screen: 306 × 171). Positions count from 1: the top left pixel is (1, 1). Pixels hold palette indices
--- 0–15; an RGB colour (`"#rrggbb"`, a `color`, `{ r, g, b }`) draws with the index whose palette colour is nearest.
---
--- ```lua
--- local c = assert(canvas.new())          -- process.stdout's display, until c:close() or the program's end
--- c:setColor(term.ColorIndex.YELLOW)
--- c:circle("fill", 150, 85, 40)
--- c:setColor("#ff8000")
--- c:line(1, 1, 306, 171)
--- c:present()                              -- only the rectangle that changed
--- ```

local errors = require("internal/errors")
local validators = require("internal/validators")
local CSI = require("internal/csi")
local events = require("events")
local color = require("color")

local canvas = {}

--- The width of a character in pixels, of `print` and of a character cell.
canvas.CHAR_WIDTH = 6
--- The height of a character in pixels.
canvas.CHAR_HEIGHT = 9

local CHAR_WIDTH, CHAR_HEIGHT = canvas.CHAR_WIDTH, canvas.CHAR_HEIGHT
local PALETTE_SIZE = 16
local MOUSE, MOUSE_MOVE, RESIZE = "mouse", "mousemove", "resize"
--- string.char takes its bytes as arguments: rows are sent in pieces of at most this many.
local CHUNK = 4096

local floor, min, max, abs, sqrt = math.floor, math.min, math.max, math.abs, math.sqrt
local char, unpack = string.char, table.unpack

--- The font's glyphs (CHAR_HEIGHT bytes per character, bit 2^x for column x), read once from a display.
local font

-- ── Colours ──────────────────────────────────────────────────────────────────────

local function channels(rgb)
    return floor(rgb / 65536) % 256, floor(rgb / 256) % 256, rgb % 256
end

--- "Redmean": a cheap approximation of how different two colours look; the TTY maps RGB onto its palette the same way.
local function distance(r1, g1, b1, r2, g2, b2)
    local mean = (r1 + r2) / 2
    local dr, dg, db = r1 - r2, g1 - g2, b1 - b2
    return (2 + mean / 256) * dr * dr + 4 * dg * dg + (2 + (255 - mean) / 256) * db * db
end

local function nearest(palette, r, g, b)
    local best, bestDistance = 0, math.huge
    for i = 0, PALETTE_SIZE - 1 do
        local pr, pg, pb = channels(palette[i])
        local d = distance(pr, pg, pb, r, g, b)
        if d < bestDistance then best, bestDistance = i, d end
    end
    return best
end

local function rgbOf(value, name, level)
    local c, err = color.from(value)
    if c == nil then
        if err == nil then errors.raise(errors.invalidArgType(name, "color", value, level + 1)) end
        errors.raise(err)
    end
    return c:toNumber()
end

--- At most `count` colours representing `colors` (median cut: split the box with the widest channel at its median).
local function medianCut(colors, count)
    if #colors == 0 or count <= 0 then return {} end
    local unique, seen = {}, {}
    for _, c in ipairs(colors) do
        if not seen[c] then
            seen[c] = true
            unique[#unique + 1] = c
        end
    end
    if #unique <= count then return unique end
    local function channel(c, which) return ({ channels(c) })[which] end
    local function widest(box)
        local best, range = 1, -1
        for which = 1, 3 do
            local lo, hi = 255, 0
            for _, c in ipairs(box) do
                local v = channel(c, which)
                if v < lo then lo = v end
                if v > hi then hi = v end
            end
            if hi - lo > range then best, range = which, hi - lo end
        end
        return best, range
    end
    local boxes = { { unpack(colors) } }
    while #boxes < count do
        local pick, pickRange, pickChannel = nil, 0, 1
        for i, box in ipairs(boxes) do
            local which, range = widest(box)
            if range > pickRange then pick, pickRange, pickChannel = i, range, which end
        end
        if pick == nil then break end
        local box = boxes[pick]
        table.sort(box, function(a, b) return channel(a, pickChannel) < channel(b, pickChannel) end)
        local middle = floor(#box / 2)
        table.remove(boxes, pick)
        table.insert(boxes, pick, { unpack(box, middle + 1) })
        table.insert(boxes, pick, { unpack(box, 1, middle) })
    end
    local result = {}
    for i, box in ipairs(boxes) do
        local r, g, b = 0, 0, 0
        for _, c in ipairs(box) do
            local cr, cg, cb = channels(c)
            r, g, b = r + cr, g + cg, b + cb
        end
        local n = #box
        result[i] = floor(r / n + 0.5) * 65536 + floor(g / n + 0.5) * 256 + floor(b / n + 0.5)
    end
    return result
end

-- ── The canvas ───────────────────────────────────────────────────────────────────

local Canvas = setmetatable({}, { __index = events.EventEmitter })
Canvas.__index = Canvas
Canvas.__name = "Canvas"
canvas.Canvas = Canvas

local function failure(code, message)
    return errors.new("Error", code, code .. ": " .. message, 3)
end

--- A canvas on the display of `options.output` (default `process.stdout`), which it takes until `close()` or the
--- program's end; nil and an error when there is none to take: `ENODEV` (a pipe, a file or a virtual TTY has no
--- display), `EBUSY` (another program holds it) or `EPERM` (a background job). `options.input` is where its mouse
--- reports arrive (default `process.stdin`), `options.background` the colour of a cleared canvas (default 0).
function canvas.new(options)
    options = options or {}
    validators.validateTable(options, "options")
    local output = options.output or process.stdout
    if output.isTTY ~= true or type(output.openFramebuffer) ~= "function" or not output:hasFramebuffer() then
        return nil, failure("ENODEV", "canvas needs a display (a screen console, a pocket computer or a monitor); "
            .. "this output has no framebuffer")
    end
    local ok, framebuffer = pcall(output.openFramebuffer, output)
    if not ok then return nil, framebuffer end
    local self = setmetatable({
        _output = output, _input = options.input or process.stdin, _framebuffer = framebuffer,
        _background = 0, _color = 15, _lineWidth = 1, _palette = {}, _pixels = {},
        _width = 0, _height = 0, _columns = 0, _rows = 0,
        _minX = 0, _minY = 0, _maxX = -1, _maxY = -1, _closed = false,
        _mouse = false, _mouseMove = false, _wasRaw = false,
    }, Canvas)
    for i = 0, PALETTE_SIZE - 1 do self._palette[i] = framebuffer:getPaletteColor(i) end
    if options.background ~= nil then self._background = self:colorIndex(options.background) end
    self:_resize()
    self._onResize = function() self:_resized() end
    self._onExit = function() self:close() end
    self._onMouse = function(event) self:_mouseInput(event) end
    output:on(RESIZE, self._onResize)
    process.on("exit", self._onExit)
    -- "newListener" comes before the listener is added, "removeListener" after it was removed.
    self:on("newListener", function(event)
        if event == MOUSE or event == MOUSE_MOVE then self:_updateMouse(event) end
    end)
    self:on("removeListener", function(event)
        if event == MOUSE or event == MOUSE_MOVE then self:_updateMouse() end
    end)
    return self
end

-- ── Size and state ───────────────────────────────────────────────────────────────

--- The width and height in pixels.
function Canvas:getDimensions() return self._width, self._height end
--- The width in pixels: CHAR_WIDTH per column.
function Canvas:getWidth() return self._width end
--- The height in pixels: CHAR_HEIGHT per row.
function Canvas:getHeight() return self._height end
--- The size of the display in character cells: columns and rows.
function Canvas:getCellDimensions() return self._columns, self._rows end

--- The palette index of a colour: an index (0–15) as it is, an RGB colour the index whose palette colour is nearest.
function Canvas:colorIndex(value)
    if type(value) == "number" then
        validators.validateInteger(value, "color", 0, PALETTE_SIZE - 1)
        return value
    end
    return nearest(self._palette, channels(rgbOf(value, "color", 2)))
end

--- The colour the drawing functions use from now on (default 15, white).
function Canvas:setColor(value) self._color = self:colorIndex(value) end
--- The drawing colour, a palette index.
function Canvas:getColor() return self._color end

--- The colour of a cleared canvas (default 0): what `clear()` fills with.
function Canvas:setBackgroundColor(value) self._background = self:colorIndex(value) end
--- The colour of a cleared canvas, a palette index.
function Canvas:getBackgroundColor() return self._background end

--- The width of lines and outlines in pixels from now on (default 1).
function Canvas:setLineWidth(width)
    validators.validateNumber(width, "width")
    if width < 0 then errors.raise(errors.outOfRange("width", ">= 0", width, 2)) end
    self._lineWidth = width
end
--- The width of lines and outlines in pixels.
function Canvas:getLineWidth() return self._lineWidth end

-- ── Pixels ───────────────────────────────────────────────────────────────────────

-- Inside, positions count from 0 (the framebuffer's); the methods take them from 1.

function Canvas:_set(x, y, index)
    if x < 0 or y < 0 or x >= self._width or y >= self._height then return end
    local at = y * self._width + x + 1
    if self._pixels[at] == index then return end
    self._pixels[at] = index
    if self._minX > self._maxX then
        self._minX, self._maxX, self._minY, self._maxY = x, x, y, y
        return
    end
    if x < self._minX then self._minX = x end
    if x > self._maxX then self._maxX = x end
    if y < self._minY then self._minY = y end
    if y > self._maxY then self._maxY = y end
end

function Canvas:_dirty(x0, y0, x1, y1)
    if self._minX > self._maxX then
        self._minX, self._minY, self._maxX, self._maxY = x0, y0, x1, y1
        return
    end
    self._minX, self._minY = min(self._minX, x0), min(self._minY, y0)
    self._maxX, self._maxY = max(self._maxX, x1), max(self._maxY, y1)
end

function Canvas:_dirtyAll()
    if self._width > 0 and self._height > 0 then self:_dirty(0, 0, self._width - 1, self._height - 1) end
end

local function position(value, name)
    validators.validateNumber(value, name)
    return floor(value) - 1
end

--- Set one pixel (default the drawing colour); pixels outside the canvas are skipped, as by every drawing function.
function Canvas:setPixel(x, y, value)
    self:_set(position(x, "x"), position(y, "y"), value == nil and self._color or self:colorIndex(value))
end

--- The palette index of a pixel, or nil outside the canvas.
function Canvas:getPixel(x, y)
    x, y = position(x, "x"), position(y, "y")
    if x < 0 or y < 0 or x >= self._width or y >= self._height then return nil end
    return self._pixels[y * self._width + x + 1]
end

local function rectangleArgs(self, x, y, width, height)
    x = x == nil and 0 or position(x, "x")
    y = y == nil and 0 or position(y, "y")
    width = width == nil and self._width - x or width
    height = height == nil and self._height - y or height
    validators.validateInteger(width, "width", 0)
    validators.validateInteger(height, "height", 0)
    return x, y, width, height
end

--- A copy of a rectangle of pixels (default the whole canvas): a list of palette indices, row after row; pixels
--- outside the canvas read as 0.
function Canvas:getPixels(x, y, width, height)
    x, y, width, height = rectangleArgs(self, x, y, width, height)
    local result, pixels, w, h = {}, self._pixels, self._width, self._height
    local n = 0
    for row = y, y + height - 1 do
        for column = x, x + width - 1 do
            n = n + 1
            result[n] = (row >= 0 and row < h and column >= 0 and column < w) and pixels[row * w + column + 1] or 0
        end
    end
    return result
end

--- Copy palette indices onto the canvas, row after row with `width` pixels per row, its top left corner at (x, y)
--- (`getPixels` gives them back): the fast way to draw a whole picture. `pixels` is a list, or a string of bytes.
function Canvas:putPixels(x, y, width, pixels)
    x, y = position(x, "x"), position(y, "y")
    validators.validateInteger(width, "width", 1)
    local isString = type(pixels) == "string"
    if not isString then validators.validateTable(pixels, "pixels") end
    local count = #pixels
    local height = math.ceil(count / width)
    local x0, x1 = max(0, x), min(self._width, x + width)
    local y0, y1 = max(0, y), min(self._height, y + height)
    if x0 >= x1 or y0 >= y1 then return end
    for row = y0, y1 - 1 do
        for column = x0, x1 - 1 do
            local at = (row - y) * width + column - x + 1
            if at > count then break end
            local index = isString and pixels:byte(at) or pixels[at]
            if type(index) ~= "number" or index < 0 or index >= PALETTE_SIZE or index % 1 ~= 0 then
                errors.raise(errors.invalidArgValue("pixels[" .. at .. "]", index, "must be a palette index (0-15)", 2))
            end
            self._pixels[row * self._width + column + 1] = index
        end
    end
    self:_dirty(x0, y0, x1 - 1, y1 - 1)
end

--- Call `fn(x, y, index)` for every pixel of a rectangle (default the whole canvas) and set the pixel to the index it
--- returns (nil keeps it), as `ImageData:mapPixel`.
function Canvas:mapPixel(fn, x, y, width, height)
    validators.validateFunction(fn, "fn")
    x, y, width, height = rectangleArgs(self, x, y, width, height)
    for row = max(0, y), min(self._height, y + height) - 1 do
        for column = max(0, x), min(self._width, x + width) - 1 do
            local result = fn(column + 1, row + 1, self._pixels[row * self._width + column + 1])
            if result ~= nil then self:_set(column, row, self:colorIndex(result)) end
        end
    end
end

-- ── Drawing ──────────────────────────────────────────────────────────────────────

--- Fill the whole canvas with one colour (default the background colour).
function Canvas:clear(value)
    local index = value == nil and self._background or self:colorIndex(value)
    local pixels = self._pixels
    for i = 1, self._width * self._height do pixels[i] = index end
    self:_dirtyAll()
end

function Canvas:_bresenham(x1, y1, x2, y2, index)
    local dx, dy = abs(x2 - x1), -abs(y2 - y1)
    local sx, sy = x1 < x2 and 1 or -1, y1 < y2 and 1 or -1
    local err = dx + dy
    while true do
        self:_set(x1, y1, index)
        if x1 == x2 and y1 == y2 then return end
        local e2 = 2 * err
        if e2 >= dy then err, x1 = err + dy, x1 + sx end
        if e2 <= dx then err, y1 = err + dx, y1 + sy end
    end
end

function Canvas:_segment(x1, y1, x2, y2, index, thickness)
    if thickness <= 1 and x1 % 1 == 0 and y1 % 1 == 0 and x2 % 1 == 0 and y2 % 1 == 0 then
        self:_bresenham(x1, y1, x2, y2, index)
        return
    end
    -- Every pixel whose centre lies within half the thickness of the segment (at least one connected pixel).
    local half = max(thickness / 2, 0.71)
    local ax, ay, dx, dy = x1 + 0.5, y1 + 0.5, x2 - x1, y2 - y1
    local length2 = dx * dx + dy * dy
    for y = max(0, floor(min(y1, y2) - half)), min(self._height - 1, math.ceil(max(y1, y2) + half)) do
        for x = max(0, floor(min(x1, x2) - half)), min(self._width - 1, math.ceil(max(x1, x2) + half)) do
            local px, py = x + 0.5, y + 0.5
            local t = length2 == 0 and 0 or max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / length2))
            local ex, ey = px - (ax + t * dx), py - (ay + t * dy)
            if ex * ex + ey * ey <= half * half then self:_set(x, y, index) end
        end
    end
end

--- Coordinates as arguments (`x1, y1, x2, y2, …`) or one list of them.
local function coordinates(...)
    local list = select("#", ...) == 1 and type(...) == "table" and ... or { ... }
    if #list % 2 ~= 0 then
        errors.raise(errors.invalidArgValue("coordinates", #list, "must be pairs of x and y", 3))
    end
    for i = 1, #list do validators.validateNumber(list[i], "coordinates[" .. i .. "]") end
    return list
end

--- Lines through the points (x1, y1), (x2, y2), … (or one list of coordinates), both ends included, in the drawing
--- colour and line width.
function Canvas:line(...)
    local list = coordinates(...)
    if #list < 4 then errors.raise(errors.invalidArgValue("coordinates", #list, "must hold at least two points", 2)) end
    for i = 1, #list - 3, 2 do
        self:_segment(list[i] - 1, list[i + 1] - 1, list[i + 2] - 1, list[i + 3] - 1, self._color, self._lineWidth)
    end
end

--- Single pixels at (x1, y1), (x2, y2), … (or one list of coordinates) in the drawing colour.
function Canvas:points(...)
    local list = coordinates(...)
    for i = 1, #list, 2 do self:_set(floor(list[i]) - 1, floor(list[i + 1]) - 1, self._color) end
end

local MODES = { "fill", "line" }

--- A rectangle of `width` × `height` pixels with its top left corner at (x, y): filled (`"fill"`) or its outline
--- (`"line"`, as thick as the line width).
function Canvas:rectangle(mode, x, y, width, height)
    validators.validateOneOf(mode, "mode", MODES)
    x, y = position(x, "x"), position(y, "y")
    validators.validateNumber(width, "width")
    validators.validateNumber(height, "height")
    width, height = floor(width), floor(height)
    local thickness = max(1, floor(self._lineWidth + 0.5))
    local x0, x1 = max(0, x), min(self._width, x + width)
    local y0, y1 = max(0, y), min(self._height, y + height)
    if x0 >= x1 or y0 >= y1 then return end
    local pixels, w, index = self._pixels, self._width, self._color
    for row = y0, y1 - 1 do
        local whole = mode == "fill" or row < y + thickness or row >= y + height - thickness
        for column = x0, x1 - 1 do
            if whole or column < x + thickness or column >= x + width - thickness then pixels[row * w + column + 1] = index end
        end
    end
    self:_dirty(x0, y0, x1 - 1, y1 - 1)
end

--- A circle around pixel (x, y) with radius `radius`: filled (`"fill"`) or its outline (`"line"`).
function Canvas:circle(mode, x, y, radius)
    validators.validateOneOf(mode, "mode", MODES)
    validators.validateNumber(x, "x")
    validators.validateNumber(y, "y")
    local cx, cy = x - 1, y - 1
    validators.validateNumber(radius, "radius")
    if radius < 0 then errors.raise(errors.outOfRange("radius", ">= 0", radius, 2)) end
    local half = self._lineWidth / 2
    local fill = mode == "fill"
    local outer = fill and radius + 0.5 or radius + max(half, 0.5)
    local inner = fill and -1 or radius - max(half, 0.5)
    for py = max(0, floor(cy - outer)), min(self._height - 1, math.ceil(cy + outer)) do
        for px = max(0, floor(cx - outer)), min(self._width - 1, math.ceil(cx + outer)) do
            local d = sqrt((px - cx) ^ 2 + (py - cy) ^ 2)
            if d < outer and d >= inner then self:_set(px, py, self._color) end
        end
    end
end

--- Fill the area of pixels of one colour around (x, y) with `color` (default the drawing colour), as a paint bucket
--- does.
function Canvas:floodFill(x, y, value)
    local index = value == nil and self._color or self:colorIndex(value)
    local target = self:getPixel(x, y)
    if target == nil or target == index then return end
    local w, h, pixels = self._width, self._height, self._pixels
    local stack = { (floor(y) - 1) * w + floor(x) - 1 }
    while #stack > 0 do
        local at = table.remove(stack)
        if pixels[at + 1] == target then
            local px = at % w
            local py = (at - px) / w
            self:_set(px, py, index)
            if px > 0 then stack[#stack + 1] = at - 1 end
            if px < w - 1 then stack[#stack + 1] = at + 1 end
            if py > 0 then stack[#stack + 1] = at - w end
            if py < h - 1 then stack[#stack + 1] = at + w end
        end
    end
end

--- Text in the display's font with its top left corner at pixel (x, y), in the drawing colour, CHAR_WIDTH ×
--- CHAR_HEIGHT pixels per byte (characters 0–255, as on the TTY). With `background` the whole cells are drawn,
--- without it only the strokes. Returns the x after the last character.
function Canvas:print(text, x, y, background)
    validators.validateString(text, "text")
    x, y = position(x, "x"), position(y, "y")
    local fg = self._color
    local bg = background ~= nil and self:colorIndex(background) or nil
    font = font or self._framebuffer:getFont()
    for i = 1, #text do
        local glyph = text:byte(i) * CHAR_HEIGHT
        local left = x + (i - 1) * CHAR_WIDTH
        for row = 0, CHAR_HEIGHT - 1 do
            local bits = font:byte(glyph + row + 1)
            for column = 0, CHAR_WIDTH - 1 do
                if bits % 2 == 1 then self:_set(left + column, y + row, fg)
                elseif bg ~= nil then self:_set(left + column, y + row, bg) end
                bits = floor(bits / 2)
            end
        end
    end
    return x + 1 + #text * CHAR_WIDTH
end

--- The highest index of a list (an image's rows may have holes where nil stands for a transparent pixel).
local function length(list)
    local n = #list
    for key in pairs(list) do
        if type(key) == "number" and key > n and key % 1 == 0 then n = key end
    end
    return n
end

--- An image's rows: rows as they are, a flat list cut at `width`.
local function toRows(img, width)
    if width == nil then return img end
    validators.validateInteger(width, "options.width", 1)
    local rows, n = {}, length(img)
    for start = 1, n, width do
        local row = {}
        for i = 0, width - 1 do
            if start + i <= n then row[i + 1] = img[start + i] end
        end
        rows[#rows + 1] = row
    end
    return rows
end

local function opaque(value) return value ~= nil and value ~= false end

--- An image with its top left corner at pixel (x, y), as `love.graphics.draw`: rows of colours (an `image` pixel
--- image too), or one flat list with `options.width`. false and nil are transparent: those pixels keep what is there.
--- `options.dither` spreads the error of colours the palette lacks onto the neighbouring pixels (Floyd–Steinberg).
function Canvas:draw(img, x, y, options)
    validators.validateTable(img, "image")
    x, y = position(x, "x"), position(y, "y")
    options = options or {}
    validators.validateTable(options, "options")
    local rows = toRows(img, options.width)
    if options.dither == true then
        self:_drawDithered(x, y, rows)
        return
    end
    for j = 1, length(rows) do
        local row = rows[j]
        if type(row) ~= "table" then
            errors.raise(errors.invalidArgValue("image[" .. j .. "]", row,
                "must be a row of colours (or give options.width for a flat image)", 2))
        end
        for i = 1, length(row) do
            if opaque(row[i]) then self:_set(x + i - 1, y + j - 1, self:colorIndex(row[i])) end
        end
    end
end

local function clamp(value)
    return value < 0 and 0 or value > 255 and 255 or floor(value + 0.5)
end

function Canvas:_drawDithered(x, y, rows)
    local height, width = length(rows), 0
    for j = 1, height do width = max(width, length(rows[j])) end
    local r, g, b, solid = {}, {}, {}, {}
    for j = 1, height do
        local row = rows[j]
        for i = 1, width do
            local value = row[i]
            if opaque(value) then
                local rgb = type(value) == "number" and self._palette[self:colorIndex(value)] or rgbOf(value, "color", 3)
                local at = (j - 1) * width + i
                r[at], g[at], b[at] = channels(rgb)
                solid[at] = true
            end
        end
    end
    local function spread(at, er, eg, eb, weight)
        if not solid[at] then return end
        r[at], g[at], b[at] = r[at] + er * weight, g[at] + eg * weight, b[at] + eb * weight
    end
    for j = 1, height do
        for i = 1, width do
            local at = (j - 1) * width + i
            if solid[at] then
                local index = nearest(self._palette, clamp(r[at]), clamp(g[at]), clamp(b[at]))
                self:_set(x + i - 1, y + j - 1, index)
                local gr, gg, gb = channels(self._palette[index])
                local er, eg, eb = r[at] - gr, g[at] - gg, b[at] - gb
                if i < width then spread(at + 1, er, eg, eb, 7 / 16) end
                if j < height then
                    if i > 1 then spread(at + width - 1, er, eg, eb, 3 / 16) end
                    spread(at + width, er, eg, eb, 5 / 16)
                    if i < width then spread(at + width + 1, er, eg, eb, 1 / 16) end
                end
            end
        end
    end
end

-- ── Palette ──────────────────────────────────────────────────────────────────────

--- The colour a palette index shows (a `color`).
function Canvas:getPaletteColor(index)
    validators.validateInteger(index, "index", 0, PALETTE_SIZE - 1)
    return (color.from(self._palette[index]))
end

function Canvas:_setPalette(index, rgb)
    self._palette[index] = rgb
    if not self._closed then self._framebuffer:setPaletteColor(index, rgb) end
end

--- Let a palette index show another colour on this display (anything `color.from` takes; until `resetPalette()` or
--- `close()`).
function Canvas:setPaletteColor(index, value)
    validators.validateInteger(index, "index", 0, PALETTE_SIZE - 1)
    self:_setPalette(index, rgbOf(value, "color", 2))
end

--- Give every palette index its default colour again.
function Canvas:resetPalette()
    if self._closed then return end
    self._framebuffer:resetPalette()
    for i = 0, PALETTE_SIZE - 1 do self._palette[i] = self._framebuffer:getPaletteColor(i) end
end

--- Choose the palette for these colours (a list, an image's pixels say; false and nil skipped): the palette indices
--- `indices` (a list, default all 16) get the colours that represent them best (median cut). Call it before drawing:
--- pixels keep their index, which then shows the new colour.
function Canvas:adaptPalette(colors, indices)
    validators.validateTable(colors, "colors")
    if indices == nil then
        indices = {}
        for i = 0, PALETTE_SIZE - 1 do indices[i + 1] = i end
    end
    validators.validateTable(indices, "indices")
    for i, index in ipairs(indices) do validators.validateInteger(index, "indices[" .. i .. "]", 0, PALETTE_SIZE - 1) end
    local rgb = {}
    for i = 1, length(colors) do
        local value = colors[i]
        if opaque(value) then
            rgb[#rgb + 1] = type(value) == "number" and self._palette[self:colorIndex(value)] or rgbOf(value, "color", 2)
        end
    end
    for i, c in ipairs(medianCut(rgb, #indices)) do self:_setPalette(indices[i], c) end
end

-- ── Showing ──────────────────────────────────────────────────────────────────────

--- Show what was drawn since the last `present()` (JS's `render()`): the rectangle around every changed pixel.
function Canvas:present()
    if self._closed or self._minX > self._maxX or not self._framebuffer:isOpen() then return end
    local x, y = self._minX, self._minY
    local width, height = self._maxX - x + 1, self._maxY - y + 1
    self._minX, self._minY, self._maxX, self._maxY = 0, 0, -1, -1
    local pixels, w, parts = self._pixels, self._width, {}
    for row = y, y + height - 1 do
        local first = row * w + x + 1
        local last = first + width - 1
        for start = first, last, CHUNK do
            parts[#parts + 1] = char(unpack(pixels, start, min(last, start + CHUNK - 1)))
        end
    end
    self._framebuffer:setPixels(x + 1, y + 1, width, height, table.concat(parts))
end

--- Give the display back: the TTY shows what it showed before (and what was written to it meanwhile), with its
--- palette. The program's end does this too.
function Canvas:close()
    if self._closed then return end
    self._closed = true
    process.off("exit", self._onExit)
    self._output:off(RESIZE, self._onResize)
    self:_stopMouse()
    self._framebuffer:close()
end

-- ── Events ───────────────────────────────────────────────────────────────────────

--- Switch the mouse reports on, over to moves and back, or off, as the listeners need (`adding`: one comes).
function Canvas:_updateMouse(adding)
    if self._closed then return end
    local move = adding == MOUSE_MOVE or self:listenerCount(MOUSE_MOVE) > 0
    local on = move or adding == MOUSE or self:listenerCount(MOUSE) > 0
    if not on then
        self:_stopMouse()
        return
    end
    if self._mouse and move == self._mouseMove then return end
    local input = self._input
    if not self._mouse then
        if input.isTTY ~= true then
            errors.raise(errors.new("Error", "ENOTTY",
                "ENOTTY: canvas mouse events need a TTY as input; this input is not one", 4))
        end
        self._mouse = true
        self._wasRaw = input.isRaw
        input:setRawMode(true)
        input:on(MOUSE, self._onMouse)
    end
    self._mouseMove = move
    self._output:write(CSI.mouse(true, { pixels = true, move = move }))
end

function Canvas:_stopMouse()
    if not self._mouse then return end
    self._mouse, self._mouseMove = false, false
    self._input:off(MOUSE, self._onMouse)
    self._output:write(CSI.mouse(false))
    if not self._wasRaw then self._input:setRawMode(false) end
end

function Canvas:_mouseInput(event)
    if self._closed then return end
    if not event.pixels then
        -- A report sent before pixels were switched on is in cells: its cell's top left pixel.
        local copy = {}
        for key, value in pairs(event) do copy[key] = value end
        copy.x, copy.y, copy.pixels = (event.x - 1) * CHAR_WIDTH + 1, (event.y - 1) * CHAR_HEIGHT + 1, true
        event = copy
    end
    self:emit(event.action == "move" and MOUSE_MOVE or MOUSE, event)
    -- A `once` listener leaves without "removeListener": switch the reports off if it was the last.
    self:_updateMouse()
end

function Canvas:_resize()
    local size = self._framebuffer:getSize()
    self._columns, self._rows, self._width, self._height = size.columns, size.rows, size.width, size.height
    local pixels, background = {}, self._background
    for i = 1, self._width * self._height do pixels[i] = background end
    self._pixels = pixels
    self._minX, self._minY, self._maxX, self._maxY = 0, 0, -1, -1
    -- The display starts black (index 0): another background has to be shown.
    if background ~= 0 then self:_dirtyAll() end
end

function Canvas:_resized()
    if self._closed then return end
    local size = self._framebuffer:getSize()
    if size.width == self._width and size.height == self._height then return end
    self:_resize()
    self:emit(RESIZE)
end

return canvas
