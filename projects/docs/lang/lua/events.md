<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# events

## once {#once}

```lua
local events = require('events')
local timer = require('timer')

local door = events.EventEmitter.new()
timer.after(1000, function() door:emit('open', 'north') end)
local side = events.once(door, 'open')   -- waits in the current task, gives the arguments
print('The ' .. side .. ' door opened.')

local _, err = events.once(door, 'close', { timeout = 5000 })   -- nil and ERR_TIMEOUT after 5 seconds
if err ~= nil then print('Nobody closed it.') end
```

## on {#on}

```lua
local events = require('events')
local timer = require('timer')

local sensor = events.EventEmitter.new()
timer.every(500, function() sensor:emit('reading', math.random()) end)
local readings = events.on(sensor, 'reading')
for args in readings do
    print(args[1])
    if args[1] > 0.9 then readings:close() end   -- stops listening, ends the loop
end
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

## EventEmitter.once {#EventEmitter.once}

```lua
local events = require('events')

local miner = events.EventEmitter.new()
miner:once('full', function() print('The inventory is full: going home.') end)
miner:emit('full')
miner:emit('full')   -- no listener any more
```

## EventEmitter.off {#EventEmitter.off}

```lua
local events = require('events')

local bus = events.EventEmitter.new()
local function show(item) print(item) end
bus:on('item', show)
bus:off('item', show)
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

## EventIterator.close {#EventIterator.close}

```lua
local events = require('events')
local system = require('system')
local timer = require('timer')

local changes = events.on(system, 'redstone')
timer.after(10000, function() changes:close() end)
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
