<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# os

## EOL {#EOL}

```lua
local nodeOs = require('os')   -- the global os stays Lua's own
local fs = require('fs')

fs.writeFileSync('/home/list.txt', table.concat({ 'coal', 'iron', 'gold' }, nodeOs.EOL) .. nodeOs.EOL)
```

## constants {#constants}

```lua
local nodeOs = require('os')

print(nodeOs.constants.signals.SIGTERM)   -- 15
```

## hostname {#hostname}

```lua
local nodeOs = require('os')

print('Hello from ' .. nodeOs.hostname() .. '!')
```

## uptime {#uptime}

```lua
local nodeOs = require('os')

print('Up for ' .. math.floor(nodeOs.uptime() / 60) .. ' minutes.')
```

## platform {#platform}

```lua
local nodeOs = require('os')

if nodeOs.platform() == 'computercraft' then print('Running in Minecraft.') end
```

## type {#type}

```lua
local nodeOs = require('os')

print(nodeOs.type() .. ' ' .. nodeOs.release())
```

## release {#release}

```lua
local nodeOs = require('os')

print('Release ' .. nodeOs.release())
```

## version {#version}

```lua
local nodeOs = require('os')

print(nodeOs.version())
```

## arch {#arch}

```lua
local nodeOs = require('os')

print(nodeOs.arch())
```

## homedir {#homedir}

```lua
local nodeOs = require('os')
local path = require('path')

print(path.join(nodeOs.homedir(), 'notes.txt'))
```

## tmpdir {#tmpdir}

```lua
local nodeOs = require('os')
local fs = require('fs')
local path = require('path')

fs.mkdirSync(path.join(nodeOs.tmpdir(), 'build-' .. process.pid), { recursive = true })
```
