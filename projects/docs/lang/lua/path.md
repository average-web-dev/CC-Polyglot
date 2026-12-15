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

## dirsep {#dirsep}

```lua
local path = require('path')

for dir in string.gmatch(process.env.PATH or '', '[^' .. path.dirsep .. ']+') do print(dir) end
```

## normpath {#normpath}

```lua
local path = require('path')

print(path.normpath('/home//me/../you/./notes.txt'))   -- "/home/you/notes.txt"
```

## isabs {#isabs}

```lua
local path = require('path')

local file = arg[1] or 'notes.txt'
print(path.isabs(file) and file or path.join(process.cwd(), file))
```

## join {#join}

```lua
local path = require('path')

print(path.join('/home', 'me', '..', 'logs', 'today.log'))   -- "/home/logs/today.log"
print(path.join('/home/me', '/etc/hosts'))                 -- "/etc/hosts": an absolute part starts again
```

## abspath {#abspath}

```lua
local path = require('path')

-- Run in /home/me: a relative path starts from the working directory.
print(path.abspath('notes.txt'))            -- "/home/me/notes.txt"
print(path.abspath('hosts', '/etc'))        -- "/etc/hosts"
```

## relpath {#relpath}

```lua
local path = require('path')

print(path.relpath('/home/me/notes.txt', '/home/me/projects'))   -- "../notes.txt"
```

## dirname {#dirname}

```lua
local path = require('path')

print(path.dirname('/home/me/notes.txt'))   -- "/home/me"
```

## basename {#basename}

```lua
local path = require('path')

print(path.basename('/home/me/notes.txt'))   -- "notes.txt"
```

## extension {#extension}

```lua
local path = require('path')

if path.extension('/home/me/miner.lua') == '.lua' then print('A Lua file.') end
```

## splitext {#splitext}

```lua
local path = require('path')

local root, ext = path.splitext('/home/me/notes.txt')
print(root, ext)                -- "/home/me/notes" ".txt"
print(path.basename(root))      -- "notes"
```

## splitpath {#splitpath}

```lua
local path = require('path')

local dir, base = path.splitpath('/home/me/notes.txt')
print(dir, base)   -- "/home/me" "notes.txt"
```
