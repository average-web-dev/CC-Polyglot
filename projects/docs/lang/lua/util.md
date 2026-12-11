<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# util

## format {#format}

```lua
local util = require('util')

print(util.format('%s has %d items (%o)', 'chest', 27, { full = false }))
-- "chest has 27 items ({ full = false })"
```

## formatWithOptions {#formatWithOptions}

```lua
local util = require('util')

print(util.formatWithOptions({ colors = true, depth = 0 }, 'state: %O', { pos = { x = 1, y = 64 } }))
```

## inspect {#inspect}

```lua
local util = require('util')

local turtle = { fuel = 812, slots = { 1, 4, 64 }, pos = { x = -12, y = 64, z = 30 } }
print(util.inspect(turtle, { breakLength = 40 }))
```

## stripVTControlCharacters {#stripVTControlCharacters}

```lua
local util = require('util')

local coloured = util.styleText('red', 'error')
print(#util.stripVTControlCharacters(coloured))   -- 5
```

## styleText {#styleText}

```lua
local util = require('util')

print(util.styleText({ 'bold', 'green' }, 'Done!'))
io.stderr:write(util.styleText('red', 'Out of fuel.') .. '\n')
```

## isDeepStrictEqual {#isDeepStrictEqual}

```lua
local util = require('util')

local before = { x = 1, items = { 'coal' } }
local after = { x = 1, items = { 'coal' } }
print(util.isDeepStrictEqual(before, after))   -- true
```

## callbackify {#callbackify}

```lua
local util = require('util')
local timersAsync = require('timers/async')

local function countItems(chest)
    timersAsync.setTimeout(100)   -- may wait: it runs as a task
    return #chest
end
local countWithCallback = util.callbackify(countItems)
countWithCallback('left', function(err, count) print(err or count) end)
```

## deprecate {#deprecate}

```lua
local util = require('util')

local oldRefuel = util.deprecate(function() print('refuelled') end, 'oldRefuel() is deprecated: use refuel()', 'DEP_MINER_1')
oldRefuel()   -- prints the warning once, then refuels
```

## debuglog {#debuglog}

```lua
local util = require('util')

local debug = util.debuglog('miner')   -- prints only when NODE_DEBUG=miner
debug('digging at %d', 42)
if debug.enabled then debug('fuel: %d', 812) end
```

## debug {#debug}

```lua
local util = require('util')

local log = util.debug('net')
log('sent %d bytes', 128)
```

## parseEnv {#parseEnv}

```lua
local util = require('util')
local fs = require('fs')

local settings = util.parseEnv(fs.readFileSync('/home/.env', 'utf8'))
print(settings.DEPTH or '32')
```

## getSystemErrorName {#getSystemErrorName}

```lua
local util = require('util')

print(util.getSystemErrorName(-2))   -- "ENOENT"
```

## getSystemErrorMessage {#getSystemErrorMessage}

```lua
local util = require('util')

print(util.getSystemErrorMessage(-2))   -- "no such file or directory"
```

## getSystemErrorMap {#getSystemErrorMap}

```lua
local util = require('util')

for errno, entry in pairs(util.getSystemErrorMap()) do print(errno, entry[1], entry[2]) end
```

## parseArgs {#parseArgs}

```lua
local util = require('util')

local parsed = util.parseArgs({
    options = { depth = { type = 'string', short = 'd', default = '32' }, verbose = { type = 'boolean' } },
    allowPositionals = true,
})
print(parsed.values.depth, parsed.values.verbose or false, #parsed.positionals)
```
