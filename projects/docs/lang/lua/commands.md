<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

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
