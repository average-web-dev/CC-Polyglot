<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# tty

## TTY {#TTY}

```lua
local tty = require('tty')

local t = tty.TTY.new(20, 5)   -- a virtual TTY, shown nowhere
t.stdout:write('hello')
print(t:readOutput())   -- hello
```

## TTY.from {#TTY.from}

```lua
local tty = require('tty')

local t = tty.TTY.from(tty.TTY.new(51, 19).handle)   -- wraps a native TTY (a console's, a monitor's)
print(t.columns)
```

## TTY.stdin {#TTY.stdin}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:input('ls\r')
print(t.stdin:readSync())   -- ls and the newline
```

## TTY.stdout {#TTY.stdout}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t.stdout:write('to the TTY')
print(t:readOutput())
```

## TTY.stderr {#TTY.stderr}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t.stderr:write('an error')
print(t:readErrorOutput())
```

## TTY.handle {#TTY.handle}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t.handle:getId())
```

## TTY.columns {#TTY.columns}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t.columns .. ' x ' .. t.rows)
```

## TTY.rows {#TTY.rows}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t.rows)   -- 19
```

## TTY.isRaw {#TTY.isRaw}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:setRawMode(true)
print(t.isRaw)   -- true
```

## TTY.setRawMode {#TTY.setRawMode}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:setRawMode(true)   -- every key at once, no echo
```

## TTY.isColor {#TTY.isColor}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t:isColor())
```

## TTY.setSize {#TTY.setSize}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:setSize(40, 12)
```

## TTY.readOutput {#TTY.readOutput}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t.stdout:write('line\n')
local text = t:readOutput()   -- waits for output
io.write(text)
```

## TTY.readErrorOutput {#TTY.readErrorOutput}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t.stderr:write('oops\n')
io.write(t:readErrorOutput())
```

## TTY.input {#TTY.input}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:input('typed\r')   -- through the line discipline, as if typed
```

## TTY.cursorColumn {#TTY.cursorColumn}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t:cursorColumn())   -- nil: a virtual TTY is not shown anywhere
```

## TTY.hasFramebuffer {#TTY.hasFramebuffer}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
print(t:hasFramebuffer())   -- false
```

## TTY.openFramebuffer {#TTY.openFramebuffer}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY has no display; a console's or a monitor's has
if t:hasFramebuffer() then t:openFramebuffer():clear(4) end
```

## ReadStream {#ReadStream}

```lua
local tty = require('tty')

local stdin = tty.ReadStream.new(tty.TTY.new(51, 19).handle)
stdin:on('data', function(text) print('read ' .. text) end)
```

## ReadStream.setFlowing {#ReadStream.setFlowing}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t.stdin:setFlowing(nil)   -- as fresh: nobody reads yet
```

## ReadStream.discard {#ReadStream.discard}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:input('typed too early\r')
t.stdin:discard()   -- drop it
```

## ReadStream.readSync {#ReadStream.readSync}

```lua
io.write('Your name? ')
local name = process.stdin:readSync()   -- a line, with its newline; nil at the end of input
if name ~= nil then print('Hello, ' .. name:gsub('\n$', '')) end
```

## ReadStream.readRawSync {#ReadStream.readRawSync}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)   -- a virtual TTY, shown nowhere
t:setRawMode(true)
t:input('\27[A')   -- the up arrow
print(string.format('%q', t.stdin:readRawSync()))
```

## ReadStream.setKeyboardProtocol {#ReadStream.setKeyboardProtocol}

```lua
process.stdin:setRawMode(true)
process.stdin:setKeyboardProtocol('legacy')   -- presses only, no releases
```

## ReadStream.getKeyboardProtocol {#ReadStream.getKeyboardProtocol}

```lua
print(process.stdin:getKeyboardProtocol())   -- kitty
```

## ReadStream.fd {#ReadStream.fd}

```lua
print(process.stdin.fd)   -- 0
```

## ReadStream.isTTY {#ReadStream.isTTY}

```lua
if not process.stdin.isTTY then print('reading a pipe') end
```

## ReadStream.readable {#ReadStream.readable}

```lua
print(process.stdin.readable)
```

## ReadStream.isRaw {#ReadStream.isRaw}

```lua
print(process.stdin.isRaw and 'raw' or 'cooked')
```

## ReadStream.isMousePixels {#ReadStream.isMousePixels}

```lua
local tty = require('tty')

process.stdout:write(tty.CSI.mouse(true, { pixels = true }))
print(process.stdin:isMousePixels())
```

## ReadStream.readableFlowing {#ReadStream.readableFlowing}

```lua
print(process.stdin.readableFlowing)   -- nil until someone reads
```

## ReadStream.setRawMode {#ReadStream.setRawMode}

```lua
process.stdin:setRawMode(true)
process.stdin:on('keydown', function(key)
    print(key.code)
    if key.code == 'KeyQ' then process.exit() end
end)
```

## ReadStream.pause {#ReadStream.pause}

```lua
process.stdin:on('data', function(line)
    process.stdin:pause()   -- no more input until the work is done
    setTimeout(function() process.stdin:resume() end, 1000)
end)
```

## ReadStream.resume {#ReadStream.resume}

```lua
process.stdin:resume()   -- flow, with or without listeners
```

## ReadStream.isPaused {#ReadStream.isPaused}

```lua
process.stdin:pause()
print(process.stdin:isPaused())   -- true
```

## ReadStream.setEncoding {#ReadStream.setEncoding}

```lua
process.stdin:setEncoding('utf8')   -- input is text already
```

## ReadStream.ref {#ReadStream.ref}

```lua
process.stdin:ref()   -- keep the process alive while it flows (the default)
```

## ReadStream.unref {#ReadStream.unref}

```lua
process.stdin:on('data', function(line) io.write(line) end)
process.stdin:unref()   -- end when nothing else is left to do
```

## ReadStream.on {#ReadStream.on}

```lua
process.stdin:on('data', function(line) io.write('> ' .. line) end)
process.stdin:on('end', function() print('bye') end)
```

## ReadStream.addListener {#ReadStream.addListener}

```lua
process.stdin:addListener('data', function(line) io.write(line) end)
```

## ReadStream.once {#ReadStream.once}

```lua
process.stdin:once('data', function(line) print('first line: ' .. line) end)
```

## ReadStream.off {#ReadStream.off}

```lua
local function echo(line) io.write(line) end
process.stdin:on('data', echo)
process.stdin:off('data', echo)
```

## ReadStream.removeListener {#ReadStream.removeListener}

```lua
local function echo(line) io.write(line) end
process.stdin:on('data', echo)
process.stdin:removeListener('data', echo)
```

## ReadStream.removeAllListeners {#ReadStream.removeAllListeners}

```lua
process.stdin:removeAllListeners('keydown')
```

## ReadStream.emit {#ReadStream.emit}

```lua
process.stdin:on('data', function(line) io.write(line) end)
process.stdin:emit('data', 'as if typed\n')
```

## ReadStream.listenerCount {#ReadStream.listenerCount}

```lua
print(process.stdin:listenerCount('data'))
```

## WriteStream {#WriteStream}

```lua
local tty = require('tty')

local t = tty.TTY.new(51, 19)
local out = tty.WriteStream.new(t.handle, t.handle:getStdout(), 1)
out:write('hello')
```

## WriteStream.fd {#WriteStream.fd}

```lua
print(process.stderr.fd)   -- 2
```

## WriteStream.isTTY {#WriteStream.isTTY}

```lua
if process.stdout.isTTY then process.stdout:write('\27[33mcolours\27[0m\n') end
```

## WriteStream.writable {#WriteStream.writable}

```lua
print(process.stdout.writable)
```

## WriteStream.cork {#WriteStream.cork}

```lua
process.stdout:cork()
for i = 1, 10 do process.stdout:write(i .. ' ') end
process.stdout:uncork()   -- one write
```

## WriteStream.uncork {#WriteStream.uncork}

```lua
process.stdout:cork()
process.stdout:write('a')
process.stdout:write('b')
process.stdout:uncork()
```

## WriteStream.writableCorked {#WriteStream.writableCorked}

```lua
process.stdout:cork()
print(process.stdout.writableCorked)   -- 1
process.stdout:uncork()
```

## WriteStream.end {#WriteStream.end}

```lua
process.stdout:close('last words\n', function() print('flushed') end)
```

## WriteStream.columns {#WriteStream.columns}

```lua
print(string.rep('-', process.stdout.columns))
```

## WriteStream.rows {#WriteStream.rows}

```lua
print(process.stdout.rows .. ' rows')
```

## WriteStream.cursorTo {#WriteStream.cursorTo}

```lua
process.stdout:cursorTo(1, 1)   -- top left (from 1)
process.stdout:write('title')
```

## WriteStream.moveCursor {#WriteStream.moveCursor}

```lua
process.stdout:write('abc')
process.stdout:moveCursor(-1, 0)
process.stdout:write('X')   -- abX
```

## WriteStream.clearLine {#WriteStream.clearLine}

```lua
process.stdout:write('working…')
process.stdout:clearLine(0)
process.stdout:cursorTo(1)
process.stdout:write('done\n')
```

## WriteStream.clearScreenDown {#WriteStream.clearScreenDown}

```lua
process.stdout:cursorTo(1, 5)
process.stdout:clearScreenDown()
```

## WriteStream.getWindowSize {#WriteStream.getWindowSize}

```lua
local size = process.stdout:getWindowSize()
print(size[1] .. ' x ' .. size[2])
```

## WriteStream.hasColors {#WriteStream.hasColors}

```lua
if process.stdout:hasColors() then print('16 colours') end
```

## WriteStream.getColorDepth {#WriteStream.getColorDepth}

```lua
print(process.stdout:getColorDepth())   -- 4: 16 colours
```

## WriteStream.getPaletteColor {#WriteStream.getPaletteColor}

```lua
local orange = process.stdout:getPaletteColor(1)
if orange ~= nil then print(orange.r, orange.g, orange.b) end
```

## WriteStream.hasFramebuffer {#WriteStream.hasFramebuffer}

```lua
if process.stdout:hasFramebuffer() then print('can draw pixels') end
```

## WriteStream.openFramebuffer {#WriteStream.openFramebuffer}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
fb:clear(4)
```

## WriteStream.on {#WriteStream.on}

```lua
process.stdout:on('resize', function() print(process.stdout.columns .. ' columns now') end)
```

## WriteStream.addListener {#WriteStream.addListener}

```lua
process.stdout:addListener('resize', function() print('resized') end)
```

## WriteStream.once {#WriteStream.once}

```lua
process.stdout:once('drain', function() print('room again') end)
```

## WriteStream.off {#WriteStream.off}

```lua
local function onResize() print('resized') end
process.stdout:on('resize', onResize)
process.stdout:off('resize', onResize)
```

## WriteStream.removeListener {#WriteStream.removeListener}

```lua
local function onResize() print('resized') end
process.stdout:on('resize', onResize)
process.stdout:removeListener('resize', onResize)
```

## WriteStream.removeAllListeners {#WriteStream.removeAllListeners}

```lua
process.stdout:removeAllListeners('resize')
```

## WriteStream.emit {#WriteStream.emit}

```lua
process.stdout:on('resize', function() print('redraw') end)
process.stdout:emit('resize')   -- redraw now
```

## WriteStream.listenerCount {#WriteStream.listenerCount}

```lua
print(process.stdout:listenerCount('resize'))
```

## WriteStream.write {#WriteStream.write}

```lua
for i = 1, 1000 do
    if not process.stdout:write(i .. '\n') then
        -- the pipe is full: a program on the loop waits for 'drain'
    end
end
```

## CSI {#CSI}

```lua
local CSI = require('tty').CSI

io.write(CSI.clearScreen .. CSI.home .. CSI.color(11) .. 'Yellow title' .. CSI.reset .. '\n')
```

## decodeInput {#decodeInput}

```lua
local tty = require('tty')

for _, input in ipairs(tty.decodeInput('a\27[A')) do print(input.type, input.code) end
```

## InputType {#InputType}

```lua
local tty = require('tty')

for _, input in ipairs(tty.decodeInput('\27[200~pasted\27[201~')) do
    if input.type == tty.InputType.PASTE then print(input.text) end
end
```

## MouseAction {#MouseAction}

```lua
local tty = require('tty')

process.stdout:write(tty.CSI.mouse(true))
process.stdin:setRawMode(true)
process.stdin:on('mouse', function(event)
    if event.action == tty.MouseAction.SCROLL then print(event.direction < 0 and 'up' or 'down') end
end)
```

## MouseButton {#MouseButton}

```lua
local tty = require('tty')

process.stdout:write(tty.CSI.mouse(true))
process.stdin:setRawMode(true)
process.stdin:on('mouse', function(event)
    if event.button == tty.MouseButton.MIDDLE then print('middle click at ' .. event.x .. ',' .. event.y) end
end)
```

## Key {#Key}

```lua
local tty = require('tty')

process.stdin:setRawMode(true)
process.stdin:on('keydown', function(event)
    if event.code == tty.Key.ENTER then print('enter') end
end)
```

## KeyboardFlag {#KeyboardFlag}

```lua
local tty = require('tty')

local flags = tty.KeyboardFlag.DISAMBIGUATE + tty.KeyboardFlag.REPORT_EVENT_TYPES
process.stdin:setRawMode(true)
process.stdout:write(tty.CSI.pushKeyboardFlags(flags))
process.on('exit', function() process.stdout:write(tty.CSI.popKeyboardFlags()) end)
```

## isatty {#isatty}

```lua
local tty = require('tty')

if not tty.isatty(1) then print('output goes to a pipe or a file') end
```

## TtyHandle.getId {#TtyHandle.getId}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print('TTY ' .. handle:getId())
```

## TtyHandle.getStdin {#TtyHandle.getStdin}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
handle:getStdin():write('ls\n')   -- as if typed
```

## TtyHandle.getStdout {#TtyHandle.getStdout}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
handle:getStdout():write('A message\n')
```

## TtyHandle.getStderr {#TtyHandle.getStderr}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
handle:getStderr():write('An error\n')
```

## TtyHandle.isRaw {#TtyHandle.isRaw}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:isRaw() and 'raw' or 'line input')
```

## TtyHandle.setRaw {#TtyHandle.setRaw}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
handle:setRaw(false)   -- back to line editing
```

## TtyHandle.getSize {#TtyHandle.getSize}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
local size = handle:getSize()
print(size.columns, size.rows)
```

## TtyHandle.isColor {#TtyHandle.isColor}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:isColor())
```

## TtyHandle.getCursorColumn {#TtyHandle.getCursorColumn}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:getCursorColumn())   -- nil: a virtual TTY is shown nowhere
```

## TtyHandle.getModes {#TtyHandle.getModes}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(string.format('%q', handle:getModes() or ''))   -- e.g. the alternate screen's sequence
```

## TtyHandle.isMousePixels {#TtyHandle.isMousePixels}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:isMousePixels())
```

## TtyHandle.getPaletteColor {#TtyHandle.getPaletteColor}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
local rgb = handle:getPaletteColor(14)   -- 0xRRGGBB, nil for a virtual TTY
if rgb ~= nil then print(string.format('#%06x', rgb)) end
```

## TtyHandle.setSize {#TtyHandle.setSize}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
handle:setSize(40, 12)
```

## TtyHandle.isResizable {#TtyHandle.isResizable}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:isResizable())   -- true: a virtual TTY
```

## TtyHandle.hasFramebuffer {#TtyHandle.hasFramebuffer}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
print(handle:hasFramebuffer())   -- false
```

## TtyHandle.openFramebuffer {#TtyHandle.openFramebuffer}

```lua
local tty = require('tty')

local handle = tty.TTY.new(51, 19).handle   -- a TtyHandle (also a console's or a monitor's)
if handle:hasFramebuffer() then handle:openFramebuffer():clear(0) end   -- as the TTY's foreground program
```

## PipeHandle.getId {#PipeHandle.getId}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print(pipe:getId())
```

## PipeHandle.read {#PipeHandle.read}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:write('text')
print(pipe:read())   -- waits for some
```

## PipeHandle.tryRead {#PipeHandle.tryRead}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print(pipe:tryRead() or '(nothing yet)')
```

## PipeHandle.write {#PipeHandle.write}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:write('\27[2J\27[Hcleared\n')
```

## PipeHandle.isFull {#PipeHandle.isFull}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
if pipe:isFull() then print('wait for the reader') end
```

## PipeHandle.getCapacity {#PipeHandle.getCapacity}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print('buffers ' .. pipe:getCapacity() .. ' characters')
```

## PipeHandle.waitDrain {#PipeHandle.waitDrain}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
for i = 1, 3 do
    if not pipe:write(i .. '\n') then pipe:waitDrain() end
end
```

## PipeHandle.notifyDrain {#PipeHandle.notifyDrain}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print(pipe:notifyDrain())   -- whether a pipe_drain event will come
```

## PipeHandle.notifyReadable {#PipeHandle.notifyReadable}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print(pipe:notifyReadable())   -- whether a pipe_readable event will come
```

## PipeHandle.acknowledge {#PipeHandle.acknowledge}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
local system = require('system')
system.on('pipe_data', function(id, data)
    if id == pipe:getId() then pipe:acknowledge() end   -- ready for the next chunk
end)
pipe:setFlowing(true)
```

## PipeHandle.setFlowing {#PipeHandle.setFlowing}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:setFlowing(true)   -- data comes as pipe_data events
```

## PipeHandle.isFlowing {#PipeHandle.isFlowing}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
print(pipe:isFlowing())   -- false
```

## PipeHandle.end {#PipeHandle.end}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:close()   -- the reader gets nil after the rest (end is a keyword in Lua)
```

## PipeHandle.isEnded {#PipeHandle.isEnded}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:close()
print(pipe:isEnded())   -- true
```

## PipeHandle.getBuffered {#PipeHandle.getBuffered}

```lua
local tty = require('tty')

local pipe = tty.TTY.new(51, 19).handle:getStdout()   -- a PipeHandle: what programs on the TTY write
pipe:write('abc')
print(pipe:getBuffered())   -- 3
```

## FramebufferHandle.getSize {#FramebufferHandle.getSize}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local size = fb:getSize()
print(size.width .. ' x ' .. size.height .. ' pixels')
```

## FramebufferHandle.isColor {#FramebufferHandle.isColor}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local fg = fb:isColor() and 14 or 15   -- orange, or white on a basic computer
fb:fill(1, 1, 20, 20, fg)
```

## FramebufferHandle.isOpen {#FramebufferHandle.isOpen}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
fb:close()
print(fb:isOpen())   -- false
```

## FramebufferHandle.setPixels {#FramebufferHandle.setPixels}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local sprite = string.rep(string.char(14), 8 * 8)   -- an 8 × 8 orange square
fb:setPixels(10, 10, 8, 8, sprite)   -- from 1
```

## FramebufferHandle.getPixels {#FramebufferHandle.getPixels}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local under = fb:getPixels(10, 10, 8, 8)   -- save what is under the sprite
fb:fill(10, 10, 8, 8, 14)
fb:setPixels(10, 10, 8, 8, under)   -- and restore it
```

## FramebufferHandle.fill {#FramebufferHandle.fill}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local size = fb:getSize()
fb:fill(1, 1, size.width, 9, 4)   -- a blue bar one cell high
```

## FramebufferHandle.clear {#FramebufferHandle.clear}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
fb:clear()   -- colour 0
```

## FramebufferHandle.getFont {#FramebufferHandle.getFont}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
local font = fb:getFont()
local glyph = font:sub(65 * 9 + 1, 66 * 9)   -- the rows of 'A'
for row = 1, 9 do
    local bits = glyph:byte(row)
    for x = 0, 5 do
        if math.floor(bits / 2 ^ x) % 2 == 1 then fb:fill(x + 1, row, 1, 1, 15) end
    end
end
```

## FramebufferHandle.getPaletteColor {#FramebufferHandle.getPaletteColor}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
print(string.format('%06x', fb:getPaletteColor(4)))   -- 0xRRGGBB
```

## FramebufferHandle.setPaletteColor {#FramebufferHandle.setPaletteColor}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
for i = 0, 15 do fb:setPaletteColor(i, i * 0x111111) end   -- 16 greys
fb:fill(1, 1, 16, 16, 8)
```

## FramebufferHandle.resetPalette {#FramebufferHandle.resetPalette}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
fb:setPaletteColor(0, 0x202040)
fb:resetPalette()
```

## FramebufferHandle.close {#FramebufferHandle.close}

```lua
local fb = process.stdout:openFramebuffer()   -- the display, until close() or the program's end
fb:clear(4)
setTimeout(function() fb:close() end, 3000)   -- the TTY shows again
```
