<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# storage

## Introduction {#_intro}

```lua
local storage = require('storage')

local job = storage.open('myprog/job')           -- /var/lib/myprog/job.json
job:get()                                        -- the value, or nil
job:set({ step = 3 })                            -- replaced atomically
job:update(function(old) return { step = (old and old.step or 0) + 1 } end)   -- under the lock
job:delete()

local log = storage.journal('/home/me/.myprog_history', { limit = 500 })
log:append('a line')
log:read()                                       -- the newest 500, oldest first

-- storage/async waits for a lock in the task: the process's other tasks go on meanwhile.
local storageAsync = require('storage/async')
storageAsync.open('myprog/job'):update(function(old) return old end)

-- A failure gives nil and an error table: a StorageError with code (ERR_STORAGE_INVALID, ERR_STORAGE_LOCKED) and
-- path, or a file system error (ENOSPC, …). A misuse raises.
local _, err = storage.lock('farm', function() print('harvesting') end, { timeout = 0 })
if err ~= nil then io.stderr:write(err.code, ': ', err.message, '\n') end
```

## DIR {#DIR}

```lua
local storage = require('storage')

print(storage.DIR)   -- /var/lib: where relative names go
```

## open {#open}

```lua
local storage = require('storage')

local settings = storage.open('/etc/myprog.json', { indent = 2 })   -- a file people may edit
settings:set({ speed = 3 })
```

## journal {#journal}

```lua
local storage = require('storage')

local moves = storage.journal('turtle/moves', { json = true, limit = 1000 })
moves:append({ x = 1, y = 64, z = -3 })
```

## lock {#lock}

```lua
local storage = require('storage')

local _, err = storage.lock('farm', function()
    -- only one process harvests at a time
    print('harvesting')
end)
if err ~= nil then print('another process harvests: ' .. err.message) end
```

## StoredValue.path {#StoredValue.path}

```lua
local storage = require('storage')

print(storage.open('myprog/job').path)   -- /var/lib/myprog/job.json
```

## StoredValue.get {#StoredValue.get}

```lua
local storage = require('storage')

local job = storage.open('myprog/job')
local state, err = job:get()
if err ~= nil then print('damaged: ' .. err.message) end   -- ERR_STORAGE_INVALID
state = state or { step = 0 }
```

## StoredValue.set {#StoredValue.set}

```lua
local storage = require('storage')

assert(storage.open('myprog/job'):set({ step = 1, done = false }))   -- true, or nil and the error
```

## StoredValue.update {#StoredValue.update}

```lua
local storage = require('storage')

local runs = storage.open('myprog/runs')
local count = assert(runs:update(function(n) return (n or 0) + 1 end))
print('run ' .. count)
```

## StoredValue.delete {#StoredValue.delete}

```lua
local storage = require('storage')

storage.open('myprog/job'):delete()
```

## StoredJournal.path {#StoredJournal.path}

```lua
local storage = require('storage')

print(storage.journal('myprog/log').path)   -- /var/lib/myprog/log.log
```

## StoredJournal.limit {#StoredJournal.limit}

```lua
local storage = require('storage')

print(storage.journal('myprog/log', { limit = 100 }).limit)   -- 100
```

## StoredJournal.append {#StoredJournal.append}

```lua
local storage = require('storage')

storage.journal('myprog/log'):append('started', 'running')
```

## StoredJournal.read {#StoredJournal.read}

```lua
local storage = require('storage')

for _, line in ipairs(assert(storage.journal('myprog/log'):read())) do print(line) end
```

## StoredJournal.rewrite {#StoredJournal.rewrite}

```lua
local storage = require('storage')

local log = storage.journal('myprog/log')
local kept = {}
for _, line in ipairs(log:read()) do
    if line ~= 'noise' then kept[#kept + 1] = line end
end
log:rewrite(kept)
```

## StoredJournal.clear {#StoredJournal.clear}

```lua
local storage = require('storage')

storage.journal('myprog/log'):clear()
```
