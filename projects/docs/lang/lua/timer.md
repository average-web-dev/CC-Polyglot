<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timer

## after {#after}

```lua
local timer = require('timer')

timer.after(3000, function() print('Three seconds later.') end)

timer.async.after(1000)   -- waits a second in the current task
print('One second later.')
```

## every {#every}

```lua
local timer = require('timer')

local ticks = 0
local clock
clock = timer.every(1000, function()
    ticks = ticks + 1
    print('tick ' .. ticks)
    if ticks == 5 then clock:cancel() end
end)

local halves = timer.async.every(500)
for count in halves do
    print('half a second, tick ' .. count)
    if count == 3 then halves:close() end   -- ends the loop and the interval
end
```

## immediate {#immediate}

```lua
local timer = require('timer')

timer.immediate(function() print('after the current code') end)
print('now')
```

## async {#async}

```lua
local timer = require('timer')

for i = 1, 1000 do
    -- … a long computation …
    if i % 100 == 0 then timer.async.immediate() end   -- let events and other work in
end
timer.async.after(250)   -- the same module as require('timer/async')
```

## Timer.cancel {#Timer.cancel}

```lua
local timer = require('timer')

local giveUp = timer.after(5000, function()
    io.stderr:write('No answer.\n')
    process.exit(1)
end)
-- … the answer came:
giveUp:cancel()
```

## Timer.isActive {#Timer.isActive}

```lua
local timer = require('timer')

local reminder = timer.after(60000, function() print('Time to refuel!') end)
print(reminder:isActive())   -- true, until it ran or was cancelled
```

## Timer.reset {#Timer.reset}

```lua
local timer = require('timer')
local system = require('system')

-- Quit after 30 s without a redstone change.
local idle = timer.after(30000, function() process.exit(0) end)
system.on('redstone', function() idle:reset() end)
```

## Timer.ref {#Timer.ref}

```lua
local timer = require('timer')

local poll = timer.every(1000, function() print('polling') end):unref()
-- … later, keep the program alive for the polling after all:
poll:ref()
```

## Timer.unref {#Timer.unref}

```lua
local timer = require('timer')

-- A status line every 10 s that does not keep the program alive on its own.
timer.every(10000, function() print('still working') end):unref()
```

## Timer.hasRef {#Timer.hasRef}

```lua
local timer = require('timer')

local t = timer.after(1000, function() end)
print(t:hasRef())   -- true
```

## IntervalIterator {#IntervalIterator}

```lua
local timer = require('timer')

local ticks = timer.async.every(1000, 'tick')
for count, value in ticks do
    print(value .. ' ' .. count)
    if count == 10 then break end
end
ticks:close()   -- leaving the loop does not stop the interval
```

## IntervalIterator.close {#IntervalIterator.close}

```lua
local timer = require('timer')

local ticks = timer.async.every(1000)
timer.after(5500, function() ticks:close() end)
for count in ticks do print('tick ' .. count) end   -- ends after the fifth tick
```
