<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# async

## run {#run}

```lua
local async = require('async')

local task = async.run('fetch-config', function(file)
    return require('fs/async').readFile(file, 'utf8')
end, '/etc/miner.cfg')
task:onComplete(function(err, text) print(err or text) end)
```

## await {#await}

```lua
local async = require('async')
local fs = require('fs')

local task = async.run(function() return 42 end)
print(async.await(task))   -- 42: waits for the task

-- fs.readFile takes its callback third (`argc`): wait for it.
local text = async.await(3, fs.readFile, '/rom/motd.txt', 'utf8')
print(text)
```

## pawait {#pawait}

```lua
local async = require('async')
local fs = require('fs')

local ok, result = async.pawait(3, fs.readFile, '/home/missing.txt', 'utf8')
if not ok then print('Could not read: ' .. result.code) end
```

## wrap {#wrap}

```lua
local async = require('async')
local fs = require('fs')

local readFile = async.wrap(3, fs.readFile)   -- (path, encoding) → contents, waiting in the task
print(readFile('/rom/motd.txt', 'utf8'))
```

## sleep {#sleep}

```lua
local async = require('async')

for i = 3, 1, -1 do
    print(i)
    async.sleep(1000)
end
print('Go!')
```

## timeout {#timeout}

```lua
local async = require('async')

local slow = async.run(function() async.sleep(10000) end)
local ok, err = pcall(async.timeout, 2000, slow)
if not ok then print(err.code) end   -- "ERR_TIMEOUT"
```

## iter {#iter}

```lua
local async = require('async')

local tasks = {}
for i = 1, 3 do
    tasks[i] = async.run(function() async.sleep(math.random(100, 1000)); return i * 10 end)
end
for index, err, value in async.iter(tasks) do
    print('task ' .. index .. ' finished: ' .. tostring(err or value))
end
```

## semaphore {#semaphore}

```lua
local async = require('async')

local lanes = async.semaphore(2)   -- at most two transfers at the same time
for i = 1, 5 do
    async.run(function()
        lanes:with(function() async.sleep(500); print('transfer ' .. i .. ' done') end)
    end)
end
```

## checkpoint {#checkpoint}

```lua
local async = require('async')
local timer = require('timer')

local worker = async.run(function()
    for i = 1, 1000000 do
        if i % 1000 == 0 then async.checkpoint() end   -- stops here once the task is closed
    end
end)
timer.after(100, function() worker:close() end)
```

## isClosing {#isClosing}

```lua
local async = require('async')

async.run(function()
    while not async.isClosing() do
        async.sleep(1000)
        print('working')
    end
end)
```

## Task {#Task}

```lua
local async = require('async')

local task = async.run('miner', function() async.sleep(500); return 'done' end)
print(task.name, task:status())   -- "miner" "pending"
print(async.await(task))          -- "done"
```

## Task.onComplete {#Task.onComplete}

```lua
local async = require('async')

async.run(function() error('no fuel') end):onComplete(function(err)
    if err then print('The task failed: ' .. tostring(err)) end
end)
```

## Task.detach {#Task.detach}

```lua
local async = require('async')

async.run(function()
    -- The parent does not wait for the logger.
    async.run(function() while true do async.sleep(5000); print('still alive') end end):detach()
    print('the parent ends now')
end)
```

## Task.close {#Task.close}

```lua
local async = require('async')
local timer = require('timer')

local blinker = async.run(function()
    while true do io.write('*'); async.sleep(500) end
end)
timer.after(3000, function() blinker:close(function() print(' stopped') end) end)
```

## Task.completed {#Task.completed}

```lua
local async = require('async')

local task = async.run(function() async.sleep(100) end)
print(task:completed())   -- false
async.await(task)
print(task:completed())   -- true
```

## Task.status {#Task.status}

```lua
local async = require('async')

local task = async.run(function() async.sleep(100) end)
print(task:status())   -- "pending": it starts at the next checkpoint
async.sleep(10)
print(task:status())   -- "suspended": it waits
```

## Task.isClosing {#Task.isClosing}

```lua
local async = require('async')

local task = async.run(function() async.sleep(1000) end)
task:close()
print(task:isClosing())   -- true until it has stopped
```

## Task.traceback {#Task.traceback}

```lua
local async = require('async')

local task = async.run(function() async.sleep(1000) end)
async.sleep(10)
print(task:traceback('where the task waits:'))
```

## Task.raiseOnError {#Task.raiseOnError}

```lua
local async = require('async')

async.run(function()
    -- A failing child fails this task instead of being handed to someone waiting for it.
    async.run(function() error('jammed') end):raiseOnError()
end)
```

## Task.name {#Task.name}

```lua
local async = require('async')

local task = async.run('refuel', function() end)
print(task.name)   -- "refuel"
```

## Semaphore {#Semaphore}

```lua
local async = require('async')

local disk = async.semaphore(1)   -- one writer at a time
async.run(function() disk:with(function() print('writing') end) end)
```

## Semaphore.acquire {#Semaphore.acquire}

```lua
local async = require('async')

local slots = async.semaphore(3)
slots:acquire()   -- waits while three tasks hold a permit
print('got a slot')
slots:release()
```

## Semaphore.release {#Semaphore.release}

```lua
local async = require('async')

local lock = async.semaphore(1)
lock:acquire()
local ok, err = pcall(function() error('failed while holding the lock') end)
lock:release()   -- give it back even after an error
if not ok then print(err) end
```

## Semaphore.with {#Semaphore.with}

```lua
local async = require('async')

local lock = async.semaphore(1)
local total = lock:with(function(a, b) return a + b end, 2, 3)
print(total)   -- 5
```
