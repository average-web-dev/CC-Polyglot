<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# system

## Signal {#Signal}

```lua
local system = require('system')

process.kill(42, system.Signal.SIGTERM)   -- the same as process.kill(42, 'SIGTERM')
```

## gameDate {#gameDate}

```lua
local system = require('system')

local now = system.gameDate()
print(string.format('day %d, %02d:%02d', system.day(), now.hour, now.min))
```

## processes {#processes}

```lua
local system = require('system')

for _, info in ipairs(system.processes()) do
    print(string.format('%4d %-8s %s', info.pid, info.state, table.concat(info.argv, ' ', 2)))
end
```

## process {#process}

```lua
local system = require('system')
local fs = require('fs')

local pid = tonumber(fs.readFileSync('/var/run/miner.pid', 'utf8'))
if system.process(pid) == nil then print('The miner is not running.') end
```

## on {#on}

```lua
local system = require('system')

system.on('redstone', function() print('A redstone input changed.') end)
system.on('processEnd', function(info, code) print('Process ' .. info.pid .. ' ended with ' .. code .. '.') end)
```

## once {#once}

```lua
local system = require('system')

system.once('disk', function(side) print('A disk was inserted on the ' .. side .. '.') end)
```

## off {#off}

```lua
local system = require('system')
local timer = require('timer')

local function onRedstone(side) print('Redstone changed on ' .. side) end
system.on('redstone', onRedstone)
timer.after(60000, function() system.off('redstone', onRedstone) end)   -- listen for a minute
```

## listenerCount {#listenerCount}

```lua
local system = require('system')

print(system.listenerCount('redstone'))
```

## emit {#emit}

```lua
local system = require('system')

-- Another program listens with system.on('door', function(state) … end).
system.emit('door', { open = true, by = 'Steve' })
```

## startTimer {#startTimer}

```lua
local system = require('system')

local id = system.startTimer(2.5)
system.on('timer', function(fired)
    if fired == id then print('Two and a half seconds are over.') end
end)
```

## cancelTimer {#cancelTimer}

```lua
local system = require('system')

local id = system.startTimer(10)
system.cancelTimer(id)
```

## setAlarm {#setAlarm}

```lua
local system = require('system')

local dawn = system.setAlarm(6)   -- 06:00 in the world
system.on('alarm', function(id)
    if id == dawn then print('Good morning!') end
end)
```

## cancelAlarm {#cancelAlarm}

```lua
local system = require('system')

local alarm = system.setAlarm(18.5)
system.cancelAlarm(alarm)
```

## shutdown {#shutdown}

```lua
local system = require('system')

print('Nothing left to do: turning off.')
system.shutdown()
```

## reboot {#reboot}

```lua
local system = require('system')
local fs = require('fs')

fs.writeFileSync('/boot.lua', 'print("new boot file")\n')
system.reboot()
```

## getHost {#getHost}

```lua
local system = require('system')

print(system.getHost())   -- the mod's name and version, and Minecraft's
```

## getComputerID {#getComputerID}

```lua
local system = require('system')

print('This is computer #' .. system.getComputerID() .. '.')
```

## computerID {#computerID}

```lua
local system = require('system')

print('turtle-' .. system.computerID())
```

## getComputerLabel {#getComputerLabel}

```lua
local system = require('system')

print(system.getComputerLabel() or 'This computer has no label.')
```

## computerLabel {#computerLabel}

```lua
local system = require('system')

print(system.computerLabel() or ('computer-' .. system.computerID()))
```

## setComputerLabel {#setComputerLabel}

```lua
local system = require('system')

system.setComputerLabel('Miner 1')   -- keeps the files when the turtle is picked up
```

## clock {#clock}

```lua
local system = require('system')

local start = system.clock()
-- … some work …
print(string.format('took %.2f s', system.clock() - start))
```

## time {#time}

```lua
local system = require('system')

local hour = system.time()
print(hour >= 6 and hour < 18 and 'Day' or 'Night')
print(string.format('Real time (UTC): %.2f', system.time('utc')))
```

## day {#day}

```lua
local system = require('system')

print('Day ' .. system.day() .. ' of the world')
```

## epoch {#epoch}

```lua
local system = require('system')

local start = system.epoch('utc')
-- … some work …
print(system.epoch('utc') - start .. ' ms of real time')
```

## sleep {#sleep}

```lua
local system = require('system')
local timerAsync = require('timer/async')

system.sleep(20)              -- one second (20 ticks); blocks the program
timerAsync.after(500)         -- half a second; other tasks of the program go on
```

## yield {#yield}

```lua
local system = require('system')

for i = 1, 10000 do
    -- … heavy work …
    if i % 1000 == 0 then system.yield() end   -- let other programs run
end
```
