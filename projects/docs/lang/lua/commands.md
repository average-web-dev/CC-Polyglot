<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

## spawn {#spawn}

```lua
local commands = require('commands')

local child = commands.spawn('time query daytime')
child.stdout:on('data', function(text) io.write(text) end)
child:on('close', function(code) print('exit ' .. code) end)
```

## exec {#exec}

```lua
local commands = require('commands')

local ok, result = pcall(commands.exec, 'time query daytime')
if ok then io.write(result.stdout) else print(result.code, result.stderr) end

local async = require('commands/async')
print(async.exec('say hi').affected)   -- waits in the task
```

## list {#list}

```lua
local commands = require('commands')

for _, name in ipairs(commands.list()) do print(name) end
```

## getDimension {#getDimension}

```lua
local commands = require('commands')

print(commands.getDimension())   -- e.g. minecraft:overworld
```

## getBlockPosition {#getBlockPosition}

```lua
local commands = require('commands')

local pos = commands.getBlockPosition()
print(pos.x, pos.y, pos.z)
```

## getBlockInfos {#getBlockInfos}

```lua
local commands = require('commands')

local pos = commands.getBlockPosition()
local blocks = commands.getBlockInfos(pos.x - 1, pos.y - 1, pos.z - 1, pos.x + 1, pos.y + 1, pos.z + 1)
print(#blocks .. ' blocks')
```

## getBlockInfo {#getBlockInfo}

```lua
local commands = require('commands')

local pos = commands.getBlockPosition()
print(commands.getBlockInfo(pos.x, pos.y - 1, pos.z).name)
```

## getEntities {#getEntities}

```lua
local commands = require('commands')

for _, entity in ipairs(commands.getEntities('@e[type=minecraft:cow]')) do print(entity.name) end
```

## CommandProcess.command {#CommandProcess.command}

```lua
local commands = require('commands')

print(commands.spawn('say hi').command)   -- say hi
```

## CommandProcess.stdout {#CommandProcess.stdout}

```lua
local commands = require('commands')

commands.spawn('time query daytime').stdout:on('data', print)
```

## CommandProcess.stderr {#CommandProcess.stderr}

```lua
local commands = require('commands')

commands.spawn('nosuchcommand').stderr:on('data', print)
```

## CommandProcess.exitCode {#CommandProcess.exitCode}

```lua
local commands = require('commands')

local child = commands.spawn('say hi')
child:on('exit', function() print(child.exitCode) end)
```

## CommandProcess.affected {#CommandProcess.affected}

```lua
local commands = require('commands')

local child = commands.spawn('kill @e[type=minecraft:item]')
child:on('exit', function() print(child.affected .. ' items removed') end)
```

## CommandProcess.on {#CommandProcess.on}

```lua
local commands = require('commands')

commands.spawn('say hi'):on('close', function(code) print('done', code) end)
```

## CommandProcess.once {#CommandProcess.once}

```lua
local commands = require('commands')

commands.spawn('say hi'):once('exit', function(code) print(code) end)
```

## CommandProcess.off {#CommandProcess.off}

```lua
local commands = require('commands')

local child = commands.spawn('say hi')
local function listener(code) print(code) end
child:on('exit', listener)
child:off('exit', listener)
```

## CommandProcess.emit {#CommandProcess.emit}

```lua
local commands = require('commands')

local child = commands.spawn('say hi')
child:emit('note', 'listeners run at once')
```

## CommandOutputStream.on {#CommandOutputStream.on}

```lua
local commands = require('commands')

commands.spawn('time query daytime').stdout:on('end', function() print('no more output') end)
```

## CommandOutputStream.once {#CommandOutputStream.once}

```lua
local commands = require('commands')

commands.spawn('time query daytime').stdout:once('data', print)
```

## CommandOutputStream.off {#CommandOutputStream.off}

```lua
local commands = require('commands')

local out = commands.spawn('say hi').stdout
out:on('data', print)
out:off('data', print)
```
