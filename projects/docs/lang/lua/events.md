<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# events

## defaultMaxListeners {#defaultMaxListeners}

```lua
local events = require('events')

events.defaultMaxListeners = 50   -- warn only from the 51st listener of one event
```

## once {#once}

```lua
local events = require('events')

local door = events.EventEmitter.new()
setTimeout(function() door:emit('open', 'north') end, 1000)
local side = events.once(door, 'open')   -- waits in the current task, gives the arguments
print('The ' .. side .. ' door opened.')
```

## on {#on}

```lua
local events = require('events')

local sensor = events.EventEmitter.new()
setInterval(function() sensor:emit('reading', math.random()) end, 500)
local readings = events.on(sensor, 'reading')
for args in readings do
    print(args[1])
    if args[1] > 0.9 then readings:close() end   -- stops listening, ends the loop
end
```

## getEventListeners {#getEventListeners}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('item', function() end)
print(#events.getEventListeners(bus, 'item'))   -- 1
```

## getMaxListeners {#getMaxListeners}

```lua
local events = require('events')

print(events.getMaxListeners(events.EventEmitter.new()))   -- 10
```

## setMaxListeners {#setMaxListeners}

```lua
local events = require('events')

local hub = events.EventEmitter.new()
events.setMaxListeners(100, hub)   -- a hub many parts of the program listen to
```

## listenerCount {#listenerCount}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('item', function() end)
print(events.listenerCount(bus, 'item'))   -- 1
```

## EventEmitter {#EventEmitter}

```lua
local events = require('events')

local furnace = events.EventEmitter.new()
function furnace:smelt(item) self:emit('done', item) end

furnace:on('done', function(item) print('Smelted ' .. item .. '.') end)
furnace:smelt('iron ore')
```

## EventEmitter.on {#EventEmitter.on}

```lua
local events = require('events')

local chest = events.EventEmitter.new()
chest:on('added', function(item, count) print('+' .. count .. ' ' .. item) end)
chest:emit('added', 'coal', 16)
```

## EventEmitter.addListener {#EventEmitter.addListener}

```lua
local events = require('events')

local chest = events.EventEmitter.new()
chest:addListener('added', function(item) print(item) end)   -- the same as on
```

## EventEmitter.prependListener {#EventEmitter.prependListener}

```lua
local events = require('events')

local log = events.EventEmitter.new()
log:on('line', function(line) print(line) end)
log:prependListener('line', function() io.write('> ') end)   -- runs first
log:emit('line', 'hello')   -- "> hello"
```

## EventEmitter.once {#EventEmitter.once}

```lua
local events = require('events')

local miner = events.EventEmitter.new()
miner:once('full', function() print('The inventory is full: going home.') end)
miner:emit('full')
miner:emit('full')   -- no listener any more
```

## EventEmitter.prependOnceListener {#EventEmitter.prependOnceListener}

```lua
local events = require('events')

local server = events.EventEmitter.new()
server:on('request', function() print('handled') end)
server:prependOnceListener('request', function() print('first request!') end)
server:emit('request')
```

## EventEmitter.off {#EventEmitter.off}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
local function show(item) print(item) end
bus:on('item', show)
bus:off('item', show)
```

## EventEmitter.removeListener {#EventEmitter.removeListener}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
local function show(item) print(item) end
bus:on('item', show)
bus:removeListener('item', show)   -- the same as off
```

## EventEmitter.removeAllListeners {#EventEmitter.removeAllListeners}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('item', function() end)
bus:on('done', function() end)
bus:removeAllListeners('item')   -- without a name: every event
```

## EventEmitter.emit {#EventEmitter.emit}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
if not bus:emit('item', 'coal') then print('Nobody listened.') end
```

## EventEmitter.listenerCount {#EventEmitter.listenerCount}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('error', function(e) print(e.message) end)
print(bus:listenerCount('error'))   -- 1
```

## EventEmitter.listeners {#EventEmitter.listeners}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('item', function() end)
for _, listener in ipairs(bus:listeners('item')) do bus:off('item', listener) end
```

## EventEmitter.eventNames {#EventEmitter.eventNames}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
bus:on('item', function() end)
bus:on('done', function() end)
print(table.concat(bus:eventNames(), ', '))   -- "item, done"
```

## EventEmitter.setMaxListeners {#EventEmitter.setMaxListeners}

```lua
local events = require('events')

local hub = events.EventEmitter.new():setMaxListeners(0)   -- 0: no warning, however many
hub:on('tick', function() end)
```

## EventEmitter.getMaxListeners {#EventEmitter.getMaxListeners}

```lua
local events = require('events')

print(events.EventEmitter.new():getMaxListeners())   -- 10
```

## errorMonitor {#errorMonitor}

```lua
local events = require('events')

local job = events.EventEmitter.new()
job:on(events.errorMonitor, function(e) print('logged: ' .. e.message) end)   -- sees it, handles nothing
job:on('error', function(e) print('handled: ' .. e.message) end)
job:emit('error', { message = 'no fuel' })
```

## EventIterator.close {#EventIterator.close}

```lua
local events = require('events')
local system = require('system')

local changes = events.on(system, 'redstone')
setTimeout(function() changes:close() end, 10000)
for args in changes do print('Redstone on ' .. args[1]) end   -- for ten seconds
```

## EmitterLike.on {#EmitterLike.on}

```lua
local events = require('events')
local system = require('system')

-- Anything with on and off (or removeListener) works with once and on: here the system's event bus.
local side = events.once(system, 'redstone')
print('Redstone on ' .. side)
```
