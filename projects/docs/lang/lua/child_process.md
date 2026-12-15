<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# child_process

## ChildProcess {#ChildProcess}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))   -- a ChildProcess
print(getmetatable(child) == child_process.ChildProcess)   -- true
```

## spawn {#spawn}

```lua
local child_process = require('child_process')

local child, err = child_process.spawn('ls', { '/rom' })   -- nil and the error: ENOENT
if child == nil then print(err.message) return end
child.stdout:on('data', function(data) io.write(data) end)
child:on('exit', function(code) print('ls exited with ' .. tostring(code)) end)
```

## exec {#exec}

```lua
local child_process = require('child_process')

-- execSync: the command line's output, or nil and the error (err.code the exit status).
local listing, err = child_process.execSync('ls /rom | head -n 3')
if listing == nil then print('ls failed with ' .. tostring(err.code)) else io.write(listing) end
```

## run {#run}

```lua
local child_process = require('child_process')

-- As os.execute: true, or nil and the error (err.code the exit status, or ENOENT).
local ok, err = child_process.run('edit', { 'notes.txt' })   -- waits, with this program's terminal
if not ok then print('edit failed: ' .. err.message) end
```

## PipeReadable.fd {#PipeReadable.fd}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out.fd)
```

## PipeReadable.isTTY {#PipeReadable.isTTY}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out.isTTY)   -- false
```

## PipeReadable.readable {#PipeReadable.readable}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out.readable)   -- true
```

## PipeReadable.readableFlowing {#PipeReadable.readableFlowing}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out.readableFlowing)   -- nil: nobody reads yet
out:on('data', function() end)
print(out.readableFlowing)   -- true
```

## PipeReadable.readableEnded {#PipeReadable.readableEnded}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('end', function() print(out.readableEnded) end)   -- true
```

## PipeReadable.pause {#PipeReadable.pause}

```lua
local child_process = require('child_process')
local timer = require('timer')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('data', function(data)
    out:pause()   -- stop for a moment
    timer.after(100, function() out:resume() end)
end)
```

## PipeReadable.resume {#PipeReadable.resume}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:pause()
out:resume()
```

## PipeReadable.isPaused {#PipeReadable.isPaused}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:pause()
print(out:isPaused())   -- true
```

## PipeReadable.setEncoding {#PipeReadable.setEncoding}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:setEncoding('utf8')   -- data are strings already
```

## PipeReadable.ref {#PipeReadable.ref}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:unref()
out:ref()   -- keep this program running while it flows again
```

## PipeReadable.unref {#PipeReadable.unref}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('data', function(data) io.write(data) end)
out:unref()   -- this program may end while it flows
```

## PipeReadable.readSync {#PipeReadable.readSync}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
local chunk = out:readSync()   -- blocks until there is data
while chunk ~= nil do
    io.write(chunk)
    chunk = out:readSync()
end
```

## PipeReadable.destroy {#PipeReadable.destroy}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:destroy()   -- not interested in the output
```

## PipeReadable.on {#PipeReadable.on}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('data', function(data) io.write(data) end)
out:on('end', function() print('done') end)
```

## PipeReadable.once {#PipeReadable.once}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:once('data', function(data) print('first: ' .. data) end)
```

## PipeReadable.off {#PipeReadable.off}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
local function onData(data) io.write(data) end
out:on('data', onData)
out:off('data', onData)
```

## PipeReadable.removeAllListeners {#PipeReadable.removeAllListeners}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:removeAllListeners('data')
```

## PipeReadable.emit {#PipeReadable.emit}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('data', function(data) io.write(data) end)
out:emit('data', 'as if read\n')
```

## PipeReadable.listenerCount {#PipeReadable.listenerCount}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out:listenerCount('data'))   -- 0
```

## PipeReadable.setRawMode {#PipeReadable.setRawMode}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:setRawMode(true)   -- a pipe has no modes: nothing happens
```

## PipeReadable.isRaw {#PipeReadable.isRaw}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out.isRaw)   -- false
```

## ChildProcess.pid {#ChildProcess.pid}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
print('started ' .. child.pid)
```

## ChildProcess.tty {#ChildProcess.tty}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
print(child.tty ~= nil)   -- true on a terminal: this program's
```

## ChildProcess.stdin {#ChildProcess.stdin}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('wc', { '-l' }))
child.stdin:write('one\ntwo\n')
child.stdin:close()
```

## ChildProcess.stdout {#ChildProcess.stdout}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
child.stdout:on('data', function(data) io.write(data) end)
```

## ChildProcess.stderr {#ChildProcess.stderr}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/nowhere' }))
child.stderr:on('data', function(data) io.write('error: ' .. data) end)
```

## ChildProcess.exitCode {#ChildProcess.exitCode}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
child:on('exit', function() print(child.exitCode) end)   -- 0
```

## ChildProcess.signalCode {#ChildProcess.signalCode}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('sleep', { '100' }))
child:kill()
child:on('exit', function() print(child.signalCode) end)   -- SIGTERM
```

## ChildProcess.killed {#ChildProcess.killed}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('sleep', { '100' }))
child:kill()
print(child.killed)   -- true
```

## ChildProcess.kill {#ChildProcess.kill}

```lua
local child_process = require('child_process')
local timer = require('timer')

local child = assert(child_process.spawn('sleep', { '100' }))
timer.after(1000, function() child:kill('SIGINT') end)
```

## ChildProcess.on {#ChildProcess.on}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
child:on('close', function(code, signal) print('closed', code, signal) end)
```

## ChildProcess.once {#ChildProcess.once}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
child:once('exit', function(code) print('exit ' .. tostring(code)) end)
```

## ChildProcess.off {#ChildProcess.off}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local function onExit(code) print(code) end
child:on('exit', onExit)
child:off('exit', onExit)
```

## ChildProcess.emit {#ChildProcess.emit}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
child:on('progress', function(n) print(n .. '%') end)
child:emit('progress', 50)
```

## PipeWritable.fd {#PipeWritable.fd}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input.fd)   -- 0
```

## PipeWritable.isTTY {#PipeWritable.isTTY}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input.isTTY)   -- false
```

## PipeWritable.writable {#PipeWritable.writable}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input.writable)   -- true until it is closed
```

## PipeWritable.writableEnded {#PipeWritable.writableEnded}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:close()
print(input.writableEnded)   -- true
```

## PipeWritable.end {#PipeWritable.end}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:write('last line\n')
input:close()   -- JS's end(): the child sees the end of input
```

## PipeWritable.destroy {#PipeWritable.destroy}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:destroy()
```

## PipeWritable.on {#PipeWritable.on}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:on('drain', function() print('room again') end)
```

## PipeWritable.once {#PipeWritable.once}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:once('close', function() print('closed') end)
```

## PipeWritable.off {#PipeWritable.off}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
local function onDrain() end
input:on('drain', onDrain)
input:off('drain', onDrain)
```

## PipeWritable.removeAllListeners {#PipeWritable.removeAllListeners}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:removeAllListeners('drain')
```

## PipeWritable.emit {#PipeWritable.emit}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:on('note', print)
input:emit('note', 'hello')
```

## PipeWritable.listenerCount {#PipeWritable.listenerCount}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input:listenerCount('drain'))   -- 0
```

## PipeWritable.write {#PipeWritable.write}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
if not input:write('a lot of text\n') then
    input:once('drain', function() print('go on') end)
end
```

## PipeWritable.columns {#PipeWritable.columns}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input.columns)   -- nil: a pipe has no width
```

## PipeWritable.rows {#PipeWritable.rows}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input.rows)   -- nil
```

## PipeWritable.hasColors {#PipeWritable.hasColors}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(input:hasColors())   -- false
```
