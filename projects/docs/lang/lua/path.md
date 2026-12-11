<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# path

## sep {#sep}

```lua
local path = require('path')

local first = string.match('/home/me/notes.txt', '^' .. path.sep .. '([^/]+)')
print(first)   -- "home"
```

## delimiter {#delimiter}

```lua
local path = require('path')

for dir in string.gmatch(process.env.PATH or '', '[^' .. path.delimiter .. ']+') do print(dir) end
```

## posix {#posix}

```lua
local path = require('path')

print(path.posix == path)   -- true: paths are always POSIX paths
```

## normalize {#normalize}

```lua
local path = require('path')

print(path.normalize('/home//me/../you/./notes.txt'))   -- "/home/you/notes.txt"
```

## isAbsolute {#isAbsolute}

```lua
local path = require('path')

local file = process.argv[3] or 'notes.txt'
print(path.isAbsolute(file) and file or path.join(process.cwd(), file))
```

## join {#join}

```lua
local path = require('path')

print(path.join('/home', 'me', '..', 'logs', 'today.log'))   -- "/home/logs/today.log"
```

## resolve {#resolve}

```lua
local path = require('path')

-- Run in /home/me: relative parts start from the working directory.
print(path.resolve('notes.txt'))       -- "/home/me/notes.txt"
print(path.resolve('/etc', 'hosts'))   -- "/etc/hosts"
```

## relative {#relative}

```lua
local path = require('path')

print(path.relative('/home/me/projects', '/home/me/notes.txt'))   -- "../notes.txt"
```

## dirname {#dirname}

```lua
local path = require('path')

print(path.dirname('/home/me/notes.txt'))   -- "/home/me"
```

## basename {#basename}

```lua
local path = require('path')

print(path.basename('/home/me/notes.txt'))           -- "notes.txt"
print(path.basename('/home/me/notes.txt', '.txt'))   -- "notes"
```

## extname {#extname}

```lua
local path = require('path')

if path.extname('/home/me/miner.lua') == '.lua' then print('A Lua file.') end
```

## parse {#parse}

```lua
local path = require('path')

local parts = path.parse('/home/me/notes.txt')
print(parts.dir, parts.name, parts.ext)   -- "/home/me" "notes" ".txt"
```

## format {#format}

```lua
local path = require('path')

print(path.format({ dir = '/home/me', name = 'notes', ext = '.bak' }))   -- "/home/me/notes.bak"
```

## toNamespacedPath {#toNamespacedPath}

```lua
local path = require('path')

print(path.toNamespacedPath('/home/me'))   -- "/home/me": only Windows has namespaced paths
```
