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

## deepcopy {#deepcopy}

```lua
local util = require('util')

local defaults = { torches = true, depth = { min = 1, max = 64 } }
local mine = util.deepcopy(defaults)
mine.depth.max = 16
print(defaults.depth.max)   -- 64: the copy has tables of its own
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

## defineCommand {#defineCommand}

```lua
local util = require('util')

local command = util.defineCommand({
    name = 'tunnel',
    description = 'Dig a tunnel.',
    options = {
        torches = { type = 'boolean', short = 't', description = 'Place torches' },
        depth = { type = 'integer', min = 1, placeholder = 'n' },
    },
    positionals = { { name = 'length', required = true, type = 'integer', min = 1 } },
    examples = { 'tunnel 20', 'tunnel -t 64' },
})

local args = command:parse()
print(args.positionals.length, args:get('torches'))
```

## Command.parse {#Command.parse}

```lua
local util = require('util')

local command = util.defineCommand({ options = { all = { type = 'boolean', short = 'a' } } })
-- --help prints the help and exits with 0; a wrong command line prints the usage and exits with 2.
local args = command:parse()
if args:get('all') then print('showing hidden files') end
```

## Command.tryParse {#Command.tryParse}

```lua
local util = require('util')

local command = util.defineCommand({ positionals = { { name = 'count', type = 'integer' } } })
local outcome = command:tryParse({ 'ten' })
if not outcome.ok and outcome.error then print(outcome.error.message) end
-- count: 'ten' is not a number
```

## Command.fail {#Command.fail}

```lua
local util = require('util')

local command = util.defineCommand({ positionals = { { name = 'from' }, { name = 'to' } } })
local args = command:parse()
if args.positionals.from == args.positionals.to then
    command:fail('from and to are the same')   -- prints the usage and exits with 2
end
```

## Command.usage {#Command.usage}

```lua
local util = require('util')

local command = util.defineCommand({ name = 'cp', positionals = { { name = 'source', required = true }, { name = 'target' } } })
print(command:usage())   -- Usage: cp <source> [target]
```

## Command.help {#Command.help}

```lua
local util = require('util')

local command = util.defineCommand({ name = 'ls', description = 'List files.' })
print(command:help(nil, 40))
```

## Command.complete {#Command.complete}

```lua
local util = require('util')

local command = util.defineCommand({ options = { sort = { choices = { 'name', 'size' } } } })
for _, candidate in ipairs(command:complete({ '--sort' }, 's')) do print(candidate) end   -- size
```

## Command.definition {#Command.definition}

```lua
local util = require('util')

local command = util.defineCommand({ name = 'ping', description = 'Send echo requests.' })
print(command.definition.description)
```

## Command.name {#Command.name}

```lua
local util = require('util')

local command = util.defineCommand({ description = 'A tool.' })
print(command.name)   -- the program's file name without .lua
```

## Command.description {#Command.description}

```lua
local util = require('util')

local command = util.defineCommand({ description = 'Refuel from the selected slot.' })
print(command.description)
```

## Args.has {#Args.has}

```lua
local util = require('util')

local command = util.defineCommand({ options = { depth = { type = 'integer', default = 32 } } })
local args = command:parse()
if not args:has('depth') then print('digging to the default depth, ' .. args:get('depth')) end
```

## Args.get {#Args.get}

```lua
local util = require('util')

local command = util.defineCommand({ options = { ignore = { multiple = true, short = 'I' } } })
local args = command:parse()
for _, pattern in ipairs(args:get('ignore')) do print('ignoring ' .. pattern) end
```

## Args.values {#Args.values}

```lua
local util = require('util')

local command = util.defineCommand({ options = { verbose = { type = 'boolean', short = 'v' } } })
local args = command:parse()
for name, value in pairs(args.values) do print(name, value) end
```

## Args.positionals {#Args.positionals}

```lua
local util = require('util')

local command = util.defineCommand({ positionals = { { name = 'files', variadic = true } } })
local args = command:parse()
for _, file in ipairs(args.positionals.files) do print(file) end
```

## Args.rest {#Args.rest}

```lua
local util = require('util')

local command = util.defineCommand({ positionals = { { name = 'program' }, { name = 'args', variadic = true, passthrough = true } } })
local args = command:parse()
print(table.concat(args.rest, ' '))
```

## Args.subcommand {#Args.subcommand}

```lua
local util = require('util')

local command = util.defineCommand({
    subcommands = {
        start = util.defineCommand({ positionals = { { name = 'unit', required = true } } }),
        stop = util.defineCommand({ positionals = { { name = 'unit', required = true } } }),
    },
})
local args = command:parse()
if args.subcommand then print(args.subcommand.name, args.subcommand.args.positionals.unit) end
```
