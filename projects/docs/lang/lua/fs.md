<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fs

## Introduction {#_intro}

```lua
-- Lua's own io: a file read line by line, another written piece by piece.
local log = assert(io.open('/var/log/door.log', 'a'))
for line in io.lines('/etc/doors.txt') do
    log:write(os.date('!%H:%M '), 'checked ', line, '\n')
end
log:close()
```

## appendFile {#appendFile}

```lua
local fs = require('fs')

assert(fs.appendFile('/var/log/door.log', os.date('!%Y-%m-%dT%H:%M:%SZ') .. ' opened\n'))
```

## attributes {#attributes}

```lua
local fs = require('fs')

local info, err = fs.attributes('/etc/miner.cfg')
if info then
    print(info.mode .. ', ' .. info.size .. ' bytes, ' .. info.permissions)
    print('changed ' .. os.date('!%Y-%m-%d %H:%M', info.modification))
else
    print('No configuration: ' .. err.code)
end
print(fs.attributes('/rom', 'mode'))   -- "directory"
```

## chdir {#chdir}

```lua
local fs = require('fs')

local ok, err = fs.chdir('/disk')
if not ok then print('No disk: ' .. err.code) end
```

## copy {#copy}

```lua
local fsAsync = require('fs/async')

local ok, err = fsAsync.copy('/home/projects', '/disk/projects', { recursive = true })
print(ok and 'Backed up to the disk.' or 'Backup failed: ' .. tostring(err))
```

## currentdir {#currentdir}

```lua
local fs = require('fs')

print('Working in ' .. fs.currentdir())
```

## dir {#dir}

```lua
local fs = require('fs')

for name, mode in fs.dir('/home') do
    print(mode == 'directory' and name .. '/' or name)
end
-- Every file below /home/projects, by its path from there.
for path, mode in fs.dir('/home/projects', { recursive = true }) do
    if mode == 'file' then print(path) end
end
```

## exists {#exists}

```lua
local fs = require('fs')

if not fs.exists('/etc/miner.cfg') then fs.writeFile('/etc/miner.cfg', 'depth=32\n') end
```

## isDir {#isDir}

```lua
local fs = require('fs')

if not fs.isDir('/var/log') then fs.mkdir('/var/log', { recursive = true }) end
```

## isFile {#isFile}

```lua
local fs = require('fs')

if fs.isFile('/disk/startup.lua') then print('The disk has a startup file.') end
```

## mkdir {#mkdir}

```lua
local fs = require('fs')

assert(fs.mkdir('/home/projects/turtle', { recursive = true }))
local ok, err = fs.mkdir('/home/projects')
if not ok then print(err.code) end   -- EEXIST
```

## readFile {#readFile}

```lua
local fs = require('fs')
local json = require('json')

local text, err = fs.readFile('/etc/miner.json')
if text == nil then
    print('No settings (' .. err.code .. '), using the defaults.')
    text = '{}'
end
local settings = json.decode(text)
```

## realpath {#realpath}

```lua
local fs = require('fs')

print(fs.realpath('/home/../rom//bin'))   -- "/rom/bin"
```

## remove {#remove}

```lua
local fs = require('fs')

fs.remove('/tmp/draft.txt', { force = true })          -- gone, or never there
assert(fs.remove('/tmp/build', { recursive = true }))  -- a directory with its contents
```

## rename {#rename}

```lua
local fs = require('fs')

local ok, err = fs.rename('/home/notes.txt', '/disk/notes.txt')
if not ok then print('Could not move the notes: ' .. tostring(err)) end
```

## rmdir {#rmdir}

```lua
local fs = require('fs')

local ok, err = fs.rmdir('/home/old')
if not ok and err.code == 'ENOTEMPTY' then print('/home/old still has files in it.') end
```

## touch {#touch}

```lua
local fs = require('fs')

assert(fs.touch('/var/run/miner.alive'))   -- created, or its time moved to now
```

## writeFile {#writeFile}

```lua
local fs = require('fs')
local json = require('json')

local ok, err = fs.writeFile('/etc/miner.json', json.encode({ depth = 32 }))
if not ok then print('Not saved: ' .. tostring(err)) end
```

## getDrive {#getDrive}

```lua
local fs = require('fs')

print(fs.getDrive('/home'))   -- "hdd"
print(fs.getDrive('/rom'))    -- "rom"
```

## getFreeSpace {#getFreeSpace}

```lua
local fs = require('fs')

local free = fs.getFreeSpace('/disk')
if free ~= 'unlimited' and free < 1024 then print('The disk is almost full.') end
```

## getCapacity {#getCapacity}

```lua
local fs = require('fs')

local capacity = fs.getCapacity('/home')
if capacity then print(math.floor(capacity / 1024) .. ' KiB in all') end
```

## isReadOnly {#isReadOnly}

```lua
local fs = require('fs')

if fs.isReadOnly('/disk') then print('The disk is write-protected.') end
```
