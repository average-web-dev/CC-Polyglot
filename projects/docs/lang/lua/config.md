<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# config

## Introduction {#_intro}

```lua
local config = require('config')

local settings = config.define('myprog', {
    speed = { type = 'number', default = 1, min = 0, description = 'How fast.' },
})
settings:get('speed')
settings:set('speed', 2)

-- A failure is an error table named ConfigError, with its code (ERR_CONFIG_INVALID, ERR_CONFIG_UNKNOWN).
local ok, err = pcall(settings.set, settings, 'speed', -1)
if not ok and err.name == 'ConfigError' then print(err.code, err.message) end
```

## ETC {#ETC}

```lua
local config = require('config')

print('settings live in ' .. config.ETC)   -- /etc
```

## Config {#Config}

```lua
local config = require('config')

-- A handle without registering it; config.define keeps one per name.
local door = config.Config.new('door', {
    delay = { type = 'number', default = 3, min = 0, description = 'Seconds the door stays open.' },
})
print(door:get('delay'))
```

## Config.name {#Config.name}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

print(settings.name)   -- myprog
```

## Config.schema {#Config.schema}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

print(settings.schema.speed.default)   -- 1
```

## Config.get {#Config.get}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

local speed = settings:get('speed')
```

## Config.has {#Config.has}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

if not settings:has('speed') then print('using the default') end
```

## Config.set {#Config.set}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

settings:set('speed', 3)
```

## Config.unset {#Config.unset}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

settings:unset('speed')   -- the default applies again
```

## Config.keys {#Config.keys}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

for _, key in ipairs(settings:keys()) do print(key) end
```

## Config.all {#Config.all}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

for key, value in pairs(settings:all()) do print(key, value) end
```

## Config.on {#Config.on}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

settings:on('change', function(change)
    print(change.key .. ': ' .. tostring(change.oldValue) .. ' -> ' .. tostring(change.value))
end)
```

## Config.once {#Config.once}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

settings:once('change', function(change) print('first change: ' .. change.path) end)
```

## Config.off {#Config.off}

```lua
local config = require('config')
local settings = config.define('myprog', { speed = { type = 'number', default = 1, min = 0 } })

local function show(change) print(change.path) end
settings:on('change', show)
settings:off('change', show)
```

## define {#define}

```lua
local config = require('config')

local door = config.define('door', {
    delay = { type = 'number', default = 3, min = 0, integer = true },
    sides = { type = 'array', items = 'string', default = { 'left' } },
})
```

## getConfig {#getConfig}

```lua
local config = require('config')

local door = config.getConfig('door')
if door then print(door:get('delay')) end
```

## names {#names}

```lua
local config = require('config')

for _, name in ipairs(config.names()) do print(name) end
```

## get {#get}

```lua
local config = require('config')

print(config.get('bash.historySize'))
```

## set {#set}

```lua
local config = require('config')

config.set('bash.historySize', 1000)
```

## unset {#unset}

```lua
local config = require('config')

config.unset('bash.historySize')
```

## option {#option}

```lua
local config = require('config')

print(config.option('bash.historySize').description)
```

## list {#list}

```lua
local config = require('config')

for _, entry in ipairs(config.list('bash.')) do
    print(entry.path, entry.value, entry.isSet and '(set)' or '')
end
```

## parse {#parse}

```lua
local config = require('config')

config.set('bash.historySize', config.parse('bash.historySize', '250'))
```

## rawGet {#rawGet}

```lua
local config = require('config')

print(config.rawGet('later.speed'))   -- as stored, defined or not
```

## rawKeys {#rawKeys}

```lua
local config = require('config')

for _, key in ipairs(config.rawKeys('later')) do print(key) end
```

## rawSet {#rawSet}

```lua
local config = require('config')

config.rawSet('later.speed', 4)   -- checked once the program defines it
```

## rawUnset {#rawUnset}

```lua
local config = require('config')

config.rawUnset('later.speed')
```

## on {#on}

```lua
local config = require('config')

config.on('change', function(change) print(change.path .. ' changed') end)
```

## once {#once}

```lua
local config = require('config')

config.once('change', function(change) print('first change: ' .. change.path) end)
```

## off {#off}

```lua
local config = require('config')

local function show(change) print(change.path) end
config.on('change', show)
config.off('change', show)
```

## ConfigOption.type {#ConfigOption.type}

```lua
local config = require('config')

config.define('lamp', { color = { type = 'string', default = 'white' } })
```

## ConfigOption.default {#ConfigOption.default}

```lua
local config = require('config')

config.define('lamp', { names = { type = 'array', default = {} } })   -- an empty table: an empty array
```

## ConfigOption.description {#ConfigOption.description}

```lua
local config = require('config')

config.define('lamp', { level = { type = 'number', default = 15, description = 'The redstone level.' } })
```

## ConfigOption.integer {#ConfigOption.integer}

```lua
local config = require('config')

config.define('lamp', { level = { type = 'number', default = 15, integer = true } })
```

## ConfigOption.min {#ConfigOption.min}

```lua
local config = require('config')

config.define('lamp', { level = { type = 'number', default = 15, min = 0 } })
```

## ConfigOption.max {#ConfigOption.max}

```lua
local config = require('config')

config.define('lamp', { level = { type = 'number', default = 15, max = 15 } })
```

## ConfigOption.enum {#ConfigOption.enum}

```lua
local config = require('config')

config.define('lamp', { mode = { type = 'string', default = 'on', enum = { 'on', 'off', 'blink' } } })
```

## ConfigOption.items {#ConfigOption.items}

```lua
local config = require('config')

config.define('lamp', { sides = { type = 'array', items = 'string', default = { 'top' } } })
```

## ConfigOption.values {#ConfigOption.values}

```lua
local config = require('config')

config.define('lamp', { levels = { type = 'object', values = 'number', default = { top = 15 } } })
```

## ConfigOption.validate {#ConfigOption.validate}

```lua
local config = require('config')

config.define('lamp', {
    level = { type = 'number', default = 15, validate = function(v)
        if v % 5 ~= 0 then return 'must be a multiple of 5' end
    end },
})
```
