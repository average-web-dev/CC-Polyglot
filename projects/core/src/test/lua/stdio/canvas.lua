-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- canvas (20.L L6h): the twin of src/test/ts/stdio/canvas.ts in Lua's form (love.graphics, positions from 1).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local canvas = require("canvas")
local color = require("color")
local term = require("term")
local tty = require("tty")
local async = require("async")
local screen = require("screen")
local TTY = tty.TTY
local C = term.ColorIndex
local RED, BLACK, WHITE, BLUE = C.RED, C.BLACK, C.WHITE, C.BLUE
local CHAR_WIDTH, CHAR_HEIGHT = canvas.CHAR_WIDTH, canvas.CHAR_HEIGHT
eq({ CHAR_WIDTH, CHAR_HEIGHT }, { 6, 9 })

-- A canvas on a real console
local c = assert(canvas.new({ output = TTY.from(screen.getConsole(1)).stdout }))
local width, height = c:getDimensions()
local columns, rows = c:getCellDimensions()
eq({ width, height }, { columns * CHAR_WIDTH, rows * CHAR_HEIGHT })
eq({ c:getWidth(), c:getHeight() }, { width, height })
c:setColor(RED)
c:circle("fill", 20, 20, 10)
c:present()
local busy, err = canvas.new({ output = TTY.from(screen.getConsole(1)).stdout })
eq(busy, nil, "one holder at a time: nil and the error")
eq(err.code, "EBUSY")
c:close()
c:close()
c:present() -- closed: nothing happens
screen.getConsole(1):openFramebuffer():close()

-- A full frame: every pixel set and shown.
do
    local full = assert(canvas.new({ output = TTY.from(screen.getConsole(1)).stdout }))
    local started = os.clock()
    full:mapPixel(function(x, y) return (x + y) % 16 end)
    full:present()
    local seconds = os.clock() - started
    eq(full:getPixel(width, height), (width + height) % 16)
    print(("canvas: a full frame of %d x %d pixels in %.0f ms"):format(width, height, seconds * 1000))
    full:close()
end

-- Mouse events in canvas pixels: the first listener switches raw mode and SGR-Pixels on, the last one off.
do
    local t = TTY.from(screen.getConsole(1))
    local mouseCanvas = assert(canvas.new({ output = t.stdout, input = t.stdin }))
    local seen = {}
    local function onMouse(e) seen[#seen + 1] = e.action .. " " .. e.x .. "," .. e.y .. " " .. tostring(e.pixels) end
    eq(t.isRaw, false)
    mouseCanvas:on("mouse", onMouse)
    eq(t.isRaw, true, "raw mode for the mouse")
    eq(t.stdin:isMousePixels(), true, "reports in pixels")
    -- A virtual TTY as input reports cells: the canvas turns them into the cell's top left pixel.
    local virtual = TTY.new()
    local virtualCanvas = assert(canvas.new({ output = TTY.from(screen.getConsole(2)).stdout, input = virtual.stdin }))
    virtualCanvas:on("mouse", onMouse)
    eq(virtual.isRaw, true)
    virtual:input("\27[<0;3;2M\27[<0;3;2m")
    async.sleep(1)
    eq(table.concat(seen, "|"), "press 13,10 true|release 13,10 true", "column 3, row 2: pixel (13, 10)")
    virtualCanvas:close()
    eq(virtual.isRaw, false)
    mouseCanvas:off("mouse", onMouse)
    eq(t.isRaw, false, "raw mode as before")
    eq(t.stdin:isMousePixels(), false)
    mouseCanvas:once("mouse", onMouse)
    eq(t.stdin:isMousePixels(), true)
    mouseCanvas:close()
    eq(t.stdin:isMousePixels(), false, "close() switches the mouse off")
    eq(t.isRaw, false)
end

-- No display: a virtual TTY, a pipe.
local none, noneErr = canvas.new({ output = TTY.new().stdout })
eq(none, nil)
eq(noneErr.code, "ENODEV")
eq(select(2, canvas.new({ output = { isTTY = false } })).code, "ENODEV")

-- Drawing, through a stand-in framebuffer that records what present() sends
local sent = {}
local closed = false
local palette = { [0] = 0x111111, 0xcc4c4c, 0x57a64e, 0x7f664c, 0x3366cc, 0xb266e5, 0x4c99b2, 0x999999,
    0x4c4c4c, 0xf2b2cc, 0x7fcc19, 0xdede6c, 0x99b2f2, 0xe57fd8, 0xf2b233, 0xf0f0f0 }
local font = screen.getConsole(1):openFramebuffer()
local fontBytes = font:getFont()
font:close()
local fake = {
    getSize = function() return { width = 12, height = 9, columns = 2, rows = 1 } end,
    isOpen = function() return not closed end,
    setPixels = function(_, x, y, w, h, pixels)
        local lines = {}
        for j = 0, h - 1 do
            local digits = {}
            for i = 1, w do digits[i] = tostring(pixels:byte(j * w + i)) end
            lines[#lines + 1] = table.concat(digits)
        end
        sent[#sent + 1] = x .. "," .. y .. "," .. w .. "x" .. h .. ":" .. table.concat(lines, "/")
    end,
    getFont = function() return fontBytes end,
    getPaletteColor = function(_, i) return palette[i] end,
    setPaletteColor = function(_, i, rgb) palette[i] = rgb end,
    resetPalette = function() end,
    close = function() closed = true end,
}
local listeners = 0
local display = {
    isTTY = true,
    hasFramebuffer = function() return true end,
    openFramebuffer = function() return fake end,
    on = function() listeners = listeners + 1 end,
    off = function() listeners = listeners - 1 end,
}
c = assert(canvas.new({ output = display }))
eq({ c:getDimensions() }, { 12, 9 }, "the framebuffer's size")
eq({ c:getCellDimensions() }, { 2, 1 })
eq(listeners, 1, "listens for 'resize'")
c:present()
eq(#sent, 0, "nothing drawn, nothing sent (the display starts black)")
c:setPixel(3, 2, RED)
c:setPixel(5, 3, BLUE)
c:present()
eq(table.concat(sent, "|"), "3,2,3x2:" .. RED .. "00/00" .. BLUE, "the rectangle around the changed pixels, from 1")
sent = {}
c:setPixel(3, 2, RED)
c:present()
eq(#sent, 0, "a pixel set to what it is changes nothing")

-- Colours: an index as it is, RGB the nearest palette entry.
eq(c:colorIndex(RED), RED)
eq(c:colorIndex("#cc4c4c"), RED)
eq(c:colorIndex({ 250, 250, 250 }), WHITE)
eq(c:colorIndex(color.from("#3366cd")), BLUE)
throws(c.colorIndex, "ERR_OUT_OF_RANGE", c, 16)
throws(c.colorIndex, "ERR_INVALID_ARG_VALUE", c, "#xyz")
eq(c:getColor(), WHITE, "draws in white by default")
eq(c:getBackgroundColor(), BLACK)
eq(c:getLineWidth(), 1)

-- Shapes, in the drawing colour.
c:clear()
c:setColor(WHITE)
c:line(1, 1, 6, 6)
eq({ c:getPixel(1, 1), c:getPixel(3, 3), c:getPixel(6, 6) }, { WHITE, WHITE, WHITE }, "a diagonal line")
eq(c:getPixel(2, 1), BLACK)
c:clear()
c:line({ 1, 1, 4, 1, 4, 4 })
eq({ c:getPixel(3, 1), c:getPixel(4, 3), c:getPixel(2, 2) }, { WHITE, WHITE, BLACK }, "a polyline from a list")
c:clear()
c:setLineWidth(3)
c:line(1, 5, 12, 5)
eq({ c:getPixel(6, 4), c:getPixel(6, 6), c:getPixel(6, 3) }, { WHITE, WHITE, BLACK }, "a line three pixels wide")
c:setLineWidth(1)
c:clear()
c:points(2, 2, 4, 4)
eq({ c:getPixel(2, 2), c:getPixel(4, 4), c:getPixel(3, 3) }, { WHITE, WHITE, BLACK })
c:clear()
c:setColor(RED)
c:circle("fill", 5, 5, 2)
eq({ c:getPixel(5, 5), c:getPixel(5, 3), c:getPixel(1, 1) }, { RED, RED, BLACK })
c:clear()
c:circle("line", 5, 5, 2)
eq({ c:getPixel(5, 5), c:getPixel(7, 5) }, { BLACK, RED }, "an outline leaves the middle")
c:clear()
c:setColor(WHITE)
c:rectangle("line", 2, 2, 4, 4)
eq({ c:getPixel(2, 2), c:getPixel(3, 3), c:getPixel(5, 5) }, { WHITE, BLACK, WHITE })
c:floodFill(3, 3, RED)
eq({ c:getPixel(3, 3), c:getPixel(4, 4), c:getPixel(2, 2), c:getPixel(1, 1) }, { RED, RED, WHITE, BLACK },
    "flood fill stops at the outline")
throws(c.rectangle, "ERR_INVALID_ARG_VALUE", c, "outline", 1, 1, 2, 2)
eq(c:getPixel(0, 1), nil)
c:setPixel(100, 100, RED) -- skipped
sent = {}
c:clear(BLACK)
c:setColor(BLUE)
c:rectangle("fill", 9, 4, 10, 2)
c:present()
local expected = {}
for y = 1, 9 do
    local line = {}
    for x = 1, 12 do line[x] = (x >= 9 and (y == 4 or y == 5)) and BLUE or BLACK end
    expected[y] = table.concat(line)
end
eq(table.concat(sent, "|"), "1,1,12x9:" .. table.concat(expected, "/"), "clear() sends everything, a rectangle is clipped")

-- Text in the display's font.
c:clear()
c:setColor(WHITE)
eq(c:print("A", 1, 1), 1 + CHAR_WIDTH, "returns the x after the text")
local top = {}
for x = 1, 6 do top[x] = c:getPixel(x, 1) == WHITE and "#" or "." end
eq(table.concat(top), ".###..", "the top row of 'A'")
c:print("A", 7, 1, BLUE)
eq(c:getPixel(7, 1), BLUE, "with a background the whole cell")

-- Whole pictures as palette indices.
c:clear()
c:putPixels(11, 8, 3, { RED, BLUE, WHITE, WHITE, BLUE, RED })
eq(c:getPixels(10, 8, 4, 2), { BLACK, RED, BLUE, 0, BLACK, WHITE, BLUE, 0 }, "clipped on the right, outside reads as 0")
eq(#c:getPixels(), 12 * 9)
c:putPixels(1, 1, 2, string.char(RED, BLUE))
eq({ c:getPixel(1, 1), c:getPixel(2, 1) }, { RED, BLUE }, "a string of bytes")
throws(c.putPixels, "ERR_INVALID_ARG_VALUE", c, 1, 1, 1, { 16 })
c:mapPixel(function(x, y, index) if index == RED then return WHITE end end)
eq({ c:getPixel(1, 1), c:getPixel(2, 1) }, { WHITE, BLUE }, "mapPixel: nil keeps a pixel")

-- Images: rows or flat with a width; false and nil are transparent.
c:clear()
c:draw({ RED, false, "#f0f0f0", BLUE }, 2, 2, { width = 2 })
eq({ c:getPixel(2, 2), c:getPixel(3, 2), c:getPixel(2, 3), c:getPixel(3, 3) }, { RED, BLACK, WHITE, BLUE })
c:draw({ { WHITE, WHITE } }, 1, 1)
eq(c:getPixel(2, 1), WHITE)
throws(c.draw, "ERR_INVALID_ARG_VALUE", c, { RED }, 1, 1)

-- Dithering: a grey between black and white becomes a mix of the two (black and white only, so nothing else is near).
c:clear()
for i = 0, 15 do
    if i ~= BLACK and i ~= WHITE then c:setPaletteColor(i, "#ff0000") end
end
local grey = {}
for i = 1, 54 do grey[i] = "#808080" end
c:draw(grey, 1, 1, { width = 6, dither = true })
local whites = 0
for y = 1, 9 do
    for x = 1, 6 do
        if c:getPixel(x, y) == WHITE then whites = whites + 1 end
    end
end
ok(whites > 15 and whites < 39, "about half white: " .. whites)

-- An adaptive palette: the colours drawn become palette entries of the display.
c:adaptPalette({ "#102030", "#102030", "#f0e0d0" }, { RED, BLUE })
local got = { palette[RED], palette[BLUE] }
table.sort(got)
eq(got, { 0x102030, 0xf0e0d0 }, "set on the framebuffer")
eq(tostring(c:getPaletteColor(RED)) == "#102030" or tostring(c:getPaletteColor(RED)) == "#f0e0d0", true)
local index = c:colorIndex("#f0e0d0")
ok(index == RED or index == BLUE)
c:close()
eq(closed, true)
eq(listeners, 0)
