<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timers

## setTimeout {#setTimeout}

```lua
local timersAsync = require('timers/async')

setTimeout(function() print('Three seconds later.') end, 3000)

timersAsync.setTimeout(1000)   -- waits a second in the current task
print('One second later.')
```

## clearTimeout {#clearTimeout}

```lua
local giveUp = setTimeout(function()
    process.stderr:write('No answer.\n')
    process.exit(1)
end, 5000)
-- … the answer came:
clearTimeout(giveUp)
```

## setInterval {#setInterval}

```lua
local timersAsync = require('timers/async')

local ticks = 0
local clock
clock = setInterval(function()
    ticks = ticks + 1
    if ticks == 5 then clearInterval(clock) end
    print('tick ' .. ticks)
end, 1000)

local halves = timersAsync.setInterval(500)
for count in halves do
    print('half a second, tick ' .. count)
    if count == 3 then halves:close() end   -- ends the loop and the interval
end
```

## clearInterval {#clearInterval}

```lua
local blink = setInterval(function() process.stdout:write('*') end, 500)
setTimeout(function() clearInterval(blink) end, 5000)
```

## setImmediate {#setImmediate}

```lua
setImmediate(function() print('after the current code') end)
print('now')
```

## clearImmediate {#clearImmediate}

```lua
local later = setImmediate(function() print('never printed') end)
clearImmediate(later)
```

## promises {#promises}

```lua
local timers = require('timers')

timers.async.setTimeout(250)   -- the same module as require('timers/async')
```

## scheduler {#scheduler}

```lua
local timersAsync = require('timers/async')

for i = 1, 1000 do
    -- … a long computation …
    if i % 100 == 0 then timersAsync.scheduler.yield() end   -- let events and other work in
end
timersAsync.scheduler.wait(1000)
```

## IntervalIterator {#IntervalIterator}

```lua
local timersAsync = require('timers/async')

local ticks = timersAsync.setInterval(1000, 'tick')
for count, value in ticks do
    print(value .. ' ' .. count)
    if count == 10 then break end
end
ticks:close()   -- leaving the loop does not stop the interval
```

## IntervalIterator.close {#IntervalIterator.close}

```lua
local timersAsync = require('timers/async')

local ticks = timersAsync.setInterval(1000)
setTimeout(function() ticks:close() end, 5500)
for count in ticks do print('tick ' .. count) end   -- ends after the fifth tick
```

## Timeout.ref {#Timeout.ref}

```lua
local poll = setInterval(function() print('polling') end, 1000):unref()
-- … later, keep the program alive for the polling after all:
poll:ref()
```

## Timeout.unref {#Timeout.unref}

```lua
-- A status line every 10 s that does not keep the program alive on its own.
setInterval(function() print('still working') end, 10000):unref()
```

## Timeout.hasRef {#Timeout.hasRef}

```lua
local timer = setTimeout(function() end, 1000)
print(timer:hasRef())   -- true
```

## Timeout.refresh {#Timeout.refresh}

```lua
local system = require('system')

-- Quit after 30 s without a redstone change.
local idle = setTimeout(function() process.exit(0) end, 30000)
system.on('redstone', function() idle:refresh() end)
```

## Timeout.close {#Timeout.close}

```lua
local reminder = setTimeout(function() print('Time to refuel!') end, 60000)
reminder:close()   -- the same as clearTimeout(reminder)
```

## Immediate.ref {#Immediate.ref}

```lua
setImmediate(function() print('runs') end):unref():ref()
```

## Immediate.unref {#Immediate.unref}

```lua
setImmediate(function() print('runs if the program is still alive') end):unref()
```

## Immediate.hasRef {#Immediate.hasRef}

```lua
local nextStep = setImmediate(function() end)
print(nextStep:hasRef())   -- true
```
