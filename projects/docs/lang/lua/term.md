<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# term

## Term {#Term}

```lua
local Term = require('term').Term
local TTY = require('tty').TTY

local term = Term.new()   -- the program's own terminal
local other = Term.new(TTY.new(51, 19))   -- a virtual one
term:print('Hello')
```

## Term.tty {#Term.tty}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
print(term.tty == nil)   -- true: no TTY given
```

## Term.getSize {#Term.getSize}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
local size = term:getSize()
print(size.width .. ' x ' .. size.height)
```

## Term.setSize {#Term.setSize}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:setSize(20, 5)   -- wrap at 20 columns, 5 rows
```

## Term.isColor {#Term.isColor}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
if term:isColor() then print('colours') end
```

## Term.getCursorPos {#Term.getCursorPos}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:write('abc')
local pos = term:getCursorPos()
print(pos.x, pos.y)   -- 4 and the row
```

## Term.setCursorPos {#Term.setCursorPos}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:clear()
term:setCursorPos({ x = 1, y = 1 })   -- the top left
term:write('Title')
```

## Term.getCursorBlink {#Term.getCursorBlink}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
print(term:getCursorBlink())
```

## Term.setCursorBlink {#Term.setCursorBlink}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:setCursorBlink(false)   -- hide the cursor while drawing
```

## Term.getTextColor {#Term.getTextColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
local saved = term:getTextColor()
term:setTextColor(termModule.ColorIndex.RED)
term:print('Error')
term:setTextColor(saved)
```

## Term.setTextColor {#Term.setTextColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
term:setTextColor(termModule.ColorIndex.LIME)
term:print('OK')
```

## Term.getBackgroundColor {#Term.getBackgroundColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
print(term:getBackgroundColor() == termModule.ColorIndex.BLACK)
```

## Term.setBackgroundColor {#Term.setBackgroundColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
term:setBackgroundColor(termModule.ColorIndex.BLUE)
term:clear()   -- a blue screen
```

## Term.setPaletteColor {#Term.setPaletteColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
term:setPaletteColor(termModule.ColorIndex.BLUE, { r = 0x87, g = 0xce, b = 0xeb })   -- sky blue
```

## Term.getPaletteColor {#Term.getPaletteColor}

```lua
local termModule = require('term')

local term = termModule.Term.new()
local blue = term:getPaletteColor(termModule.ColorIndex.BLUE)
if blue ~= nil then print(blue.r, blue.g, blue.b) end
```

## Term.resetPalette {#Term.resetPalette}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:resetPalette()   -- every colour shows its default again
```

## Term.write {#Term.write}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:setCursorPos({ x = 1, y = 1 })
term:write('Score: 10')   -- cut off at the right edge
```

## Term.print {#Term.print}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:print('A long line wraps at the width of the terminal and scrolls at the bottom.')
```

## Term.blit {#Term.blit}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:blit('Hi!', '0e4', 'fff')   -- white, orange and yellow on black
```

## Term.clear {#Term.clear}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:clear()
term:setCursorPos({ x = 1, y = 1 })
```

## Term.clearLine {#Term.clearLine}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:setCursorPos({ x = 1, y = 5 })
term:clearLine()
term:write('Updated')
```

## Term.scroll {#Term.scroll}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
term:scroll(1)   -- everything one row up
```

## Term.tabulate {#Term.tabulate}

```lua
local termModule = require('term')

local term = termModule.Term.new()
term:tabulate({ 'bin', 'etc', 'home' }, termModule.ColorIndex.LIME, { 'notes.txt', 'todo.txt' })
```

## Term.page {#Term.page}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
local fs = require('fs')

term:page(fs.readFileSync('/rom/motd.txt', 'utf8'))
```

## Term.readInput {#Term.readInput}

```lua
local termModule = require('term')

local term = termModule.Term.new()
process.stdin:setRawMode(true)
local input = term:readInput()
if input ~= nil and input.type == termModule.InputType.MOUSE then print('click at ' .. input.x .. ',' .. input.y) end
```

## Term.readKey {#Term.readKey}

```lua
local termModule = require('term')

local term = termModule.Term.new()
process.stdin:setRawMode(true)
local key = term:readKey()
if key ~= nil and key.code == termModule.Key.ENTER then print('enter') end
```

## Term.readChar {#Term.readChar}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
process.stdin:setRawMode(true)
io.write('Continue? [y/n] ')
local answer = term:readChar()
print(answer == 'y' and 'yes' or 'no')
```

## Term.readLine {#Term.readLine}

```lua
local Term = require('term').Term

local term = Term.new()   -- on process.stdin / process.stdout
io.write('Name: ')
local name = term:readLine()
print('Hello, ' .. (name or 'nobody'))
```

## ColorIndex {#ColorIndex}

```lua
local termModule = require('term')

local term = termModule.Term.new()
term:setTextColor(termModule.ColorIndex.ORANGE)   -- 14
term:print('Warning')
```

## Key {#Key}

```lua
local termModule = require('term')

local term = termModule.Term.new()
process.stdin:setRawMode(true)
local key = term:readKey()
if key ~= nil and key.code == termModule.Key.ARROW_UP then print('up') end
```

## InputType {#InputType}

```lua
local termModule = require('term')

local term = termModule.Term.new()
process.stdin:setRawMode(true)
local input = term:readInput()
if input ~= nil and input.type == termModule.InputType.KEY_UP then print('released ' .. input.code) end
```

## MouseAction {#MouseAction}

```lua
local termModule = require('term')

local term = termModule.Term.new()
local CSI = require('tty').CSI

process.stdout:write(CSI.mouse(true))
process.stdin:setRawMode(true)
local input = term:readInput()
if input ~= nil and input.action == termModule.MouseAction.SCROLL then print(input.direction) end
```

## MouseButton {#MouseButton}

```lua
local termModule = require('term')

local term = termModule.Term.new()
local CSI = require('tty').CSI

process.stdout:write(CSI.mouse(true))
process.stdin:setRawMode(true)
local input = term:readInput()
if input ~= nil and input.button == termModule.MouseButton.RIGHT then print('right click') end
```
