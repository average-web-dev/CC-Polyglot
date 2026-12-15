<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# color

## new {#new}

```lua
local color = require('color')

local orange = color.new(255, 128, 0)
local glass = color.new(200, 230, 255, 0.5)   -- alpha 0–1, as in CSS
print(orange, glass)   -- #ff8000  #c8e6ff80
```

## from {#from}

```lua
local color = require('color')

local sky = assert(color.from('#87ceeb'))
local red = color.from(0xff0000)
local bad, err = color.from('#nope')   -- nil and an error for text that is no colour
print(sky, red, err.code)
```

## isColor {#isColor}

```lua
local color = require('color')

print(color.isColor(color.new(0, 0, 0)), color.isColor({ r = 0, g = 0, b = 0 }))   -- true false
```

## dye {#dye}

```lua
local color = require('color')
local redstone = require('redstone')

redstone.setBundledOutput('back', { [color.dye.red] = true, [color.dye.lightBlue] = true })
```

## DyeIds {#DyeIds}

```lua
local color = require('color')

for name, id in pairs(color.dye) do print(name, id) end
```

## Color.r {#Color.r}

```lua
local color = require('color')

local sky = color.from('#87ceeb')
print(sky.r, sky.g, sky.b)   -- 135 206 235
```

## Color.g {#Color.g}

```lua
local color = require('color')

print(color.from('#00ff00').g)   -- 255
```

## Color.b {#Color.b}

```lua
local color = require('color')

print(color.from('#0000ff').b)   -- 255
```

## Color.a {#Color.a}

```lua
local color = require('color')

print(color.new(0, 0, 0).a, color.new(0, 0, 0, 0.25).a)   -- 1 0.25
```

## Color.equals {#Color.equals}

```lua
local color = require('color')

local a, b = color.from('#87ceeb'), color.new(135, 206, 235)
print(a:equals(b), a == b)   -- true true
```

## Color.add {#Color.add}

```lua
local color = require('color')

local mix = color.new(100, 0, 0) + color.new(0, 0, 200)
print(mix, color.new(100, 0, 0):add(color.new(0, 0, 200)))   -- #6400c8 #6400c8
```

## Color.lighten {#Color.lighten}

```lua
local color = require('color')

print(color.from('#336699'):lighten(0.5))   -- #99b3cc
```

## Color.darken {#Color.darken}

```lua
local color = require('color')

print(color.from('#87ceeb'):darken(0.5))   -- #446776
```

## Color.withAlpha {#Color.withAlpha}

```lua
local color = require('color')

print(color.from('#ff0000'):withAlpha(0.5))   -- #ff000080
```

## Color.toNumber {#Color.toNumber}

```lua
local color = require('color')

print(string.format('0x%06x', color.from('#87ceeb'):toNumber()))   -- 0x87ceeb
```

## Color.toHex {#Color.toHex}

```lua
local color = require('color')

local sky = color.new(135, 206, 235)
print(sky:toHex(), tostring(sky))   -- #87ceeb #87ceeb
```
