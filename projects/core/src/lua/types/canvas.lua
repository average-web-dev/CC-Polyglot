-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta canvas

---Pixel graphics on a display through its framebuffer (after LÖVE's `love.graphics` and `ImageData`): CHAR_WIDTH ×
---CHAR_HEIGHT pixels per character cell, positions from 1, pixels palette indices 0–15.
---@class CanvasModule
---@field CHAR_WIDTH integer The width of a character in pixels (6).
---@field CHAR_HEIGHT integer The height of a character in pixels (9).
local canvas = {}

---A colour to draw with: a palette index (0–15), or an RGB colour (anything `color.from` takes but a number) that
---becomes the nearest index.
---@alias CanvasColor integer|string|Color|RgbaChannels|number[]

---@class CanvasOptions
---@field output? tty.WriteStream The display to draw on (default process.stdout).
---@field input? tty.ReadStream Where the display's mouse reports arrive (default process.stdin).
---@field background? CanvasColor The colour of a cleared canvas (default 0).

---@class ImageOptions
---@field width? integer The width of a flat image (a list of colours, row after row).
---@field dither? boolean Spread the error of colours the palette lacks onto the neighbouring pixels (Floyd–Steinberg).

---Pixel graphics on a display: drawing changes the canvas's own pixels, `present()` shows what changed. Events
---(`on`, `once`, `off`): "mouse" (presses, drags, releases and the wheel, `x` / `y` in pixels from 1), "mousemove"
---(motion without a button) and "resize" (the canvas was cleared to the display's new size).
---@class Canvas: events.EventEmitter
local Canvas = {}

---A canvas on the display of `options.output`, which it takes until `close()` or the program's end; nil and an error
---(`ENODEV`, `EBUSY`, `EPERM`) when there is none to take.
---@param options? CanvasOptions
---@return Canvas|nil canvas
---@return table? err
function canvas.new(options) end

---The width and height in pixels.
---@return integer width
---@return integer height
function Canvas:getDimensions() end

---The width in pixels.
---@return integer
function Canvas:getWidth() end

---The height in pixels.
---@return integer
function Canvas:getHeight() end

---The size of the display in character cells.
---@return integer columns
---@return integer rows
function Canvas:getCellDimensions() end

---The palette index of a colour: an index as it is, an RGB colour the nearest index.
---@param color CanvasColor
---@return integer
function Canvas:colorIndex(color) end

---The colour the drawing functions use from now on (default 15, white).
---@param color CanvasColor
function Canvas:setColor(color) end

---The drawing colour, a palette index.
---@return integer
function Canvas:getColor() end

---The colour of a cleared canvas (default 0).
---@param color CanvasColor
function Canvas:setBackgroundColor(color) end

---The colour of a cleared canvas, a palette index.
---@return integer
function Canvas:getBackgroundColor() end

---The width of lines and outlines in pixels from now on (default 1).
---@param width number
function Canvas:setLineWidth(width) end

---The width of lines and outlines in pixels.
---@return number
function Canvas:getLineWidth() end

---Set one pixel (default the drawing colour); pixels outside the canvas are skipped.
---@param x number
---@param y number
---@param color? CanvasColor
function Canvas:setPixel(x, y, color) end

---The palette index of a pixel, or nil outside the canvas.
---@param x number
---@param y number
---@return integer|nil
function Canvas:getPixel(x, y) end

---A copy of a rectangle of pixels (default the whole canvas), row after row; pixels outside read as 0.
---@param x? number
---@param y? number
---@param width? integer
---@param height? integer
---@return integer[]
function Canvas:getPixels(x, y, width, height) end

---Copy palette indices (a list or a string of bytes) onto the canvas, `width` pixels per row, its top left corner at
---(x, y).
---@param x number
---@param y number
---@param width integer
---@param pixels integer[]|string
function Canvas:putPixels(x, y, width, pixels) end

---Set every pixel of a rectangle (default the whole canvas) to what `fn(x, y, index)` returns (nil keeps it).
---@param fn fun(x: integer, y: integer, index: integer): CanvasColor|nil
---@param x? number
---@param y? number
---@param width? integer
---@param height? integer
function Canvas:mapPixel(fn, x, y, width, height) end

---Fill the whole canvas with one colour (default the background colour).
---@param color? CanvasColor
function Canvas:clear(color) end

---Lines through the points (x1, y1), (x2, y2), … (or one list of coordinates) in the drawing colour and line width.
---@param ... number|number[]
function Canvas:line(...) end

---Single pixels at (x1, y1), (x2, y2), … (or one list of coordinates) in the drawing colour.
---@param ... number|number[]
function Canvas:points(...) end

---A rectangle of `width` × `height` pixels with its top left corner at (x, y), filled or its outline.
---@param mode "fill"|"line"
---@param x number
---@param y number
---@param width number
---@param height number
function Canvas:rectangle(mode, x, y, width, height) end

---A circle around pixel (x, y) with radius `radius`, filled or its outline.
---@param mode "fill"|"line"
---@param x number
---@param y number
---@param radius number
function Canvas:circle(mode, x, y, radius) end

---Fill the area of pixels of one colour around (x, y) (default the drawing colour), as a paint bucket does.
---@param x number
---@param y number
---@param color? CanvasColor
function Canvas:floodFill(x, y, color) end

---Text in the display's font at pixel (x, y) in the drawing colour; with `background` the whole cells. Returns the x
---after the last character.
---@param text string
---@param x number
---@param y number
---@param background? CanvasColor
---@return integer
function Canvas:print(text, x, y, background) end

---An image with its top left corner at pixel (x, y): rows of colours, or a flat list with `options.width`; false and
---nil are transparent.
---@param image (CanvasColor|false)[][]|(CanvasColor|false)[]
---@param x number
---@param y number
---@param options? ImageOptions
function Canvas:draw(image, x, y, options) end

---The colour a palette index shows.
---@param index integer
---@return Color
function Canvas:getPaletteColor(index) end

---Let a palette index show another colour on this display (until `resetPalette()` or `close()`).
---@param index integer
---@param color string|integer|Color|RgbaChannels|number[]
function Canvas:setPaletteColor(index, color) end

---Give every palette index its default colour again.
function Canvas:resetPalette() end

---Choose the palette for these colours: the indices `indices` (default all 16) get the colours that represent them
---best (median cut).
---@param colors (CanvasColor|false)[]
---@param indices? integer[]
function Canvas:adaptPalette(colors, indices) end

---Show what was drawn since the last `present()`: the rectangle around every changed pixel.
function Canvas:present() end

---Give the display back to the TTY, with its palette; the program's end does this too.
function Canvas:close() end

return canvas
