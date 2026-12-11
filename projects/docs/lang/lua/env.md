<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# env

## get {#get}

```lua
local env = require('env')

local editor = env.get('EDITOR') or 'edit'
print('Opening with ' .. editor)
```

## set {#set}

```lua
local env = require('env')

env.set('MINER_DEPTH', '32')   -- programs started from now on see it
```

## unset {#unset}

```lua
local env = require('env')

env.unset('NODE_DEBUG')   -- stop the debug output of util.debuglog
```

## has {#has}

```lua
local env = require('env')

if not env.has('HOME') then env.set('HOME', '/home') end
```

## all {#all}

```lua
local env = require('env')

local vars = env.all()
local names = {}
for name in pairs(vars) do names[#names + 1] = name end
table.sort(names)
for _, name in ipairs(names) do print(name .. '=' .. vars[name]) end
```
