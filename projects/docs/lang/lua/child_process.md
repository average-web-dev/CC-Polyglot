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
io.write(child.stdout:read('a'))   -- waits in the task until ls closed its output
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

## PipeReadable.read {#PipeReadable.read}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
local first = out:read('l')   -- a line; nil at the end
local rest = out:read('a')
print(first, #rest)
```

## PipeReadable.lines {#PipeReadable.lines}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
for line in out:lines() do print(line) end
```

## PipeReadable.seek {#PipeReadable.seek}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(select(2, out:seek()).code)   -- ESPIPE: a pipe has no position
```

## PipeReadable.close {#PipeReadable.close}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out:read('l'))
out:close()   -- the rest goes nowhere
```

## PipeReadable.ref {#PipeReadable.ref}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:unref()
out:ref()   -- keep this program running while a read waits again
```

## PipeReadable.unref {#PipeReadable.unref}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:unref()   -- this program may end while a read waits
print(out:read())
```

## PipeReadable.on {#PipeReadable.on}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('keydown', function(key) print(key.code) end)   -- the output decoded as keys (event mode)
```

## PipeReadable.once {#PipeReadable.once}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:once('keydown', function(key) print('first key: ' .. key.code) end)
```

## PipeReadable.off {#PipeReadable.off}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
local function onKey(key) print(key.code) end
out:on('keydown', onKey)
out:off('keydown', onKey)   -- read works again
```

## PipeReadable.removeAllListeners {#PipeReadable.removeAllListeners}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:removeAllListeners('keydown')
```

## PipeReadable.emit {#PipeReadable.emit}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
out:on('paste', function(paste) print(paste.text) end)
out:emit('paste', { type = 'paste', text = 'as if pasted', sequence = '' })
```

## PipeReadable.listenerCount {#PipeReadable.listenerCount}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/rom' }))
local out = child.stdout   -- a PipeReadable
print(out:listenerCount('keydown'))   -- 0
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
for line in child.stdout:lines() do print('> ' .. line) end
```

## ChildProcess.stderr {#ChildProcess.stderr}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('ls', { '/nowhere' }))
io.write('error: ' .. child.stderr:read('a'))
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

## PipeWritable.end {#PipeWritable.end}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:write('last line\n')
input:close()   -- JS's end(): the child sees the end of input
```

## PipeWritable.write {#PipeWritable.write}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:write('a lot of text\n', 42, '\n')   -- a full pipe waits until cat caught up
input:close()
io.write(child.stdout:read('a'))
```

## PipeWritable.flush {#PipeWritable.flush}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:setvbuf('full')
input:write('one\n'):write('two\n')
input:flush()   -- one write
```

## PipeWritable.setvbuf {#PipeWritable.setvbuf}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
input:setvbuf('line')   -- each line once it is complete
```

## PipeWritable.seek {#PipeWritable.seek}

```lua
local child_process = require('child_process')

local child = assert(child_process.spawn('cat'))
local input = child.stdin   -- a PipeWritable
print(select(2, input:seek()).code)   -- ESPIPE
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
