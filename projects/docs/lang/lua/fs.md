<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fs

## access {#access}

```lua
local fs = require('fs')

if pcall(fs.accessSync, '/disk/startup.lua', fs.constants.R_OK) then
    print('The disk has a startup file.')
else
    print('No startup file on the disk.')
end
```

## appendFile {#appendFile}

```lua
local fs = require('fs')

fs.appendFileSync('/var/log/door.log', os.date('!%Y-%m-%dT%H:%M:%SZ') .. ' opened\n')
```

## copyFile {#copyFile}

```lua
local fs = require('fs')

-- Fails with EEXIST instead of overwriting an existing backup.
fs.copyFileSync('/etc/hosts', '/disk/hosts.bak', fs.constants.COPYFILE_EXCL)
```

## cp {#cp}

```lua
local fsAsync = require('fs/async')

fsAsync.cp('/home/projects', '/disk/projects', { recursive = true })
print('Backed up to the disk.')
```

## exists {#exists}

```lua
local fs = require('fs')

if not fs.existsSync('/etc/miner.cfg') then fs.writeFileSync('/etc/miner.cfg', 'depth=32\n') end
```

## lstat {#lstat}

```lua
local fs = require('fs')

-- A computer has no links, so lstat gives what stat gives.
local stats = fs.lstatSync('/rom')
print(stats:isDirectory(), stats.readOnly)   -- true true
```

## mkdir {#mkdir}

```lua
local fs = require('fs')

fs.mkdirSync('/home/logs/2026', { recursive = true })   -- creates /home/logs too
```

## readdir {#readdir}

```lua
local fs = require('fs')

for _, entry in ipairs(fs.readdirSync('/home', { withFileTypes = true })) do
    print(entry:isDirectory() and entry.name .. '/' or entry.name)
end
```

## readFile {#readFile}

```lua
local fs = require('fs')
local fsAsync = require('fs/async')

local text = fs.readFileSync('/rom/motd.txt', 'utf8')    -- decoded as UTF-8
local bytes = fs.readFileSync('/home/song.dfpwm')       -- the bytes, as a string

fs.readFile('/etc/hostname', 'utf8', function(err, name)
    if err then print(err.message) else print('I am ' .. name) end
end)

local settings = fsAsync.readFile('/etc/miner.cfg', 'utf8')   -- waits in the current task
print(#text, #bytes, settings)
```

## realpath {#realpath}

```lua
local fs = require('fs')

print(fs.realpathSync('../rom/./bin'))   -- "/rom/bin", run in /home
```

## rename {#rename}

```lua
local fs = require('fs')

-- Keep the previous log as log.1.
fs.renameSync('/var/log/door.log', '/var/log/door.log.1')
```

## rm {#rm}

```lua
local fs = require('fs')

fs.rmSync('/tmp/build', { recursive = true, force = true })   -- no error if it is not there
```

## rmdir {#rmdir}

```lua
local fs = require('fs')

fs.rmdirSync('/home/empty')   -- fails with ENOTEMPTY if anything is left in it
```

## stat {#stat}

```lua
local fs = require('fs')

local stats = fs.statSync('/home/notes.txt', { throwIfNoEntry = false })
if stats == nil then
    print('No notes yet.')
else
    print(stats.size .. ' bytes, changed ' .. os.date('%c', math.floor(stats.mtimeMs / 1000)))
end
```

## unlink {#unlink}

```lua
local fs = require('fs')

fs.unlinkSync('/home/old.js')
```

## writeFile {#writeFile}

```lua
local fs = require('fs')
local fsAsync = require('fs/async')

fs.writeFileSync('/etc/miner.cfg', 'depth=32\n')
fs.writeFileSync('/home/raw.bin', '\x43\x43')                     -- bytes are strings too
fsAsync.writeFile('/home/hello.txt', 'Hello!\n', { flag = 'a' })   -- append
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

## constants {#constants}

```lua
local fs = require('fs')

fs.accessSync('/home', fs.constants.R_OK + fs.constants.W_OK)   -- the flags are bits
fs.copyFileSync('a.txt', 'b.txt', fs.constants.COPYFILE_EXCL)
```

## F_OK {#F_OK}

```lua
local fs = require('fs')

fs.accessSync('/etc/hosts', fs.F_OK)   -- raises ENOENT if it does not exist
```

## R_OK {#R_OK}

```lua
local fs = require('fs')

fs.accessSync('/rom/motd.txt', fs.R_OK)
```

## W_OK {#W_OK}

```lua
local fs = require('fs')

local ok, err = pcall(fs.accessSync, '/rom', fs.W_OK)
if not ok then print(err.code) end   -- "EROFS"
```

## X_OK {#X_OK}

```lua
local fs = require('fs')

fs.accessSync('/rom/os/bin/ls.js', fs.X_OK)
```
