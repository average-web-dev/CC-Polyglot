<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# image

## blitDigit {#blitDigit}

```lua
local image = require('image')

print(image.blitDigit(15), image.blitDigit(0))   -- 0 f
```

## parseImage {#parseImage}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

local smiley = image.parseImage('4 4\n\n4444\n')
image.drawImage(t, smiley, 2, 2)
```

## loadImage {#loadImage}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

local logo, err = image.loadImage('/logo.nfp')
if logo then image.drawImage(t, logo, 1, 1) else print(err.message) end
```

## parseNft {#parseNft}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

local sign = image.parseNft('\30' .. 'eSTOP')
image.drawImage(t, sign, 1, 1)
```

## loadNft {#loadNft}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

local banner = assert(image.loadNft('/banner.nft'))
image.drawImage(t, banner, 1, 1)
```

## drawPixel {#drawPixel}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

image.drawPixel(t, 3, 2, term.ColorIndex.RED)
```

## drawLine {#drawLine}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

image.drawLine(t, 1, 1, 10, 4, term.ColorIndex.YELLOW)
```

## drawBox {#drawBox}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

image.drawBox(t, 2, 2, 12, 6, term.ColorIndex.WHITE)
```

## drawFilledBox {#drawFilledBox}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

image.drawFilledBox(t, 3, 3, 11, 5, term.ColorIndex.BLUE)
```

## drawImage {#drawImage}

```lua
local image = require('image')
local term = require('term')
local t = term.Term.new()

image.drawImage(t, { { 1, false, 1 }, { false, 1, false } }, 4, 2)
```

## NftRow {#NftRow}

```lua
local image = require('image')

local row = image.parseNft('\31' .. '1hi')[1]
print(row.text, row.foreground, row.background)   -- hi 11 ff
```
