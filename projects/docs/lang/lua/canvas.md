<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# canvas

## new {#new}

```lua
local canvas = require('canvas')

local c, err = canvas.new()
if c == nil then print('no display: ' .. err.code) return end
c:circle('fill', 50, 40, 20)
c:present()
```

## CHAR_WIDTH {#CHAR_WIDTH}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local columns = c:getCellDimensions()
print(columns * canvas.CHAR_WIDTH == c:getWidth())   -- true
```

## CHAR_HEIGHT {#CHAR_HEIGHT}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:print('one line', 1, 1)
c:print('the next', 1, 1 + canvas.CHAR_HEIGHT)
c:present()
```

## Canvas {#Canvas}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setColor('#ff8000')
c:rectangle('fill', 10, 10, 40, 20)
c:present()
```

## Canvas.getDimensions {#Canvas.getDimensions}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local width, height = c:getDimensions()
c:line(1, 1, width, height)
c:present()
```

## Canvas.getWidth {#Canvas.getWidth}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:line(1, 1, c:getWidth(), 1)
c:present()
```

## Canvas.getHeight {#Canvas.getHeight}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:line(1, 1, 1, c:getHeight())
c:present()
```

## Canvas.getCellDimensions {#Canvas.getCellDimensions}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local columns, rows = c:getCellDimensions()
print(columns .. ' x ' .. rows .. ' cells')
```

## Canvas.colorIndex {#Canvas.colorIndex}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

print(c:colorIndex('#cc4c4c'))   -- the nearest palette index, 1 by default
```

## Canvas.setColor {#Canvas.setColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setColor(1)
c:circle('fill', 30, 30, 10)
c:setColor('#3366cc')
c:circle('line', 30, 30, 14)
c:present()
```

## Canvas.getColor {#Canvas.getColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setColor('#f0f0f0')
print(c:getColor())   -- 15
```

## Canvas.setBackgroundColor {#Canvas.setBackgroundColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setBackgroundColor(4)
c:clear()   -- blue all over
c:present()
```

## Canvas.getBackgroundColor {#Canvas.getBackgroundColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

print(c:getBackgroundColor())   -- 0
```

## Canvas.setLineWidth {#Canvas.setLineWidth}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setLineWidth(3)
c:line(10, 10, 90, 40)
c:present()
```

## Canvas.getLineWidth {#Canvas.getLineWidth}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

print(c:getLineWidth())   -- 1
```

## Canvas.setPixel {#Canvas.setPixel}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setPixel(10, 10, 1)
c:setPixel(11, 10)   -- in the drawing colour
c:present()
```

## Canvas.getPixel {#Canvas.getPixel}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setPixel(10, 10, 1)
print(c:getPixel(10, 10), c:getPixel(0, 0))   -- 1 nil
```

## Canvas.getPixels {#Canvas.getPixels}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local pixels = c:getPixels(1, 1, 4, 2)
print(#pixels)   -- 8
```

## Canvas.putPixels {#Canvas.putPixels}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:putPixels(1, 1, 2, { 1, 4, 4, 1 })   -- a 2 x 2 checker
c:present()
```

## Canvas.mapPixel {#Canvas.mapPixel}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:mapPixel(function(x, y) return (x + y) % 16 end)
c:present()
```

## Canvas.clear {#Canvas.clear}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:clear(4)
c:present()
```

## Canvas.line {#Canvas.line}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:line(10, 10, 60, 10, 35, 40, 10, 10)   -- a triangle
c:present()
```

## Canvas.points {#Canvas.points}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:points(10, 10, 12, 10, 14, 10)
c:present()
```

## Canvas.rectangle {#Canvas.rectangle}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:rectangle('fill', 10, 10, 40, 20)
c:rectangle('line', 8, 8, 44, 24)
c:present()
```

## Canvas.circle {#Canvas.circle}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:circle('fill', 50, 40, 20)
c:present()
```

## Canvas.floodFill {#Canvas.floodFill}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:circle('line', 50, 40, 20)
c:floodFill(50, 40, 11)
c:present()
```

## Canvas.print {#Canvas.print}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local x = c:print('Score: ', 4, 4)
c:print('3', x, 4, 1)   -- on red
c:present()
```

## Canvas.draw {#Canvas.draw}

```lua
local canvas = require('canvas')
local image = require('image')
local c = assert(canvas.new())

c:draw({ { 1, false, 1 }, { false, 1, false } }, 10, 10)
c:draw(image.parseImage('e0e\n0e0\n'), 20, 10)
c:present()
```

## Canvas.getPaletteColor {#Canvas.getPaletteColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

print(tostring(c:getPaletteColor(1)))   -- #cc4c4c
```

## Canvas.setPaletteColor {#Canvas.setPaletteColor}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setPaletteColor(1, '#ff0000')
c:setColor(1)
c:circle('fill', 30, 30, 10)
c:present()
```

## Canvas.resetPalette {#Canvas.resetPalette}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:setPaletteColor(1, '#ff0000')
c:resetPalette()
```

## Canvas.adaptPalette {#Canvas.adaptPalette}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

local colors = { '#102030', '#203040', '#f0e0d0' }
c:adaptPalette(colors)
c:draw(colors, 1, 1, { width = 3 })
c:present()
```

## Canvas.present {#Canvas.present}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:circle('fill', 50, 40, 20)
c:present()
```

## Canvas.close {#Canvas.close}

```lua
local canvas = require('canvas')
local c = assert(canvas.new())

c:circle('fill', 50, 40, 20)
c:present()
c:close()   -- the TTY again
```
