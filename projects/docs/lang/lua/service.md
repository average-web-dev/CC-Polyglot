<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# service

## register {#register}

```lua
local service = require('service')

local name = service.register({
    name = 'farm',
    description = 'Harvests the wheat field',
    exec = '/home/farm.lua',
    restart = 'on-failure',
    enabled = true,            -- started at boot
})
service.start(name)
```

## unregister {#unregister}

```lua
local service = require('service')

service.stop('farm')
service.unregister('farm')   -- removes /etc/services/farm.json
```

## list {#list}

```lua
local service = require('service')

for _, unit in ipairs(service.list()) do print(string.format('%-16s %s', unit.name, unit.state)) end
```

## status {#status}

```lua
local service = require('service')

local status = service.status('farm')
print(status.state, status.pid)
```

## start {#start}

```lua
local service = require('service')

service.start('farm')   -- returns once it runs

-- In a task, without blocking the process's other tasks:
local serviceAsync = require('service/async')
serviceAsync.start('farm')
```

## stop {#stop}

```lua
local service = require('service')

service.stop('farm')   -- returns once it ended
```

## restart {#restart}

```lua
local service = require('service')

service.restart('farm')
```

## reload {#reload}

```lua
local service = require('service')

service.reload('farm')   -- its 'reload' listeners run
```

## enable {#enable}

```lua
local service = require('service')

service.enable('farm')   -- start it at boot
```

## disable {#disable}

```lua
local service = require('service')

service.disable('farm')
```

## logs {#logs}

```lua
local service = require('service')

for _, line in ipairs(service.logs('farm', 10)) do print(line) end
```

## ready {#ready}

```lua
local service = require('service')

-- In a unit of type 'notify': the units after it wait until it says it is up.
local modem = require('peripheral').find('modem')[1]
service.ready()
```

## current {#current}

```lua
local service = require('service')

local name = service.current()
print(name == nil and 'started by hand' or 'running as the service ' .. name)
```

## on {#on}

```lua
local service = require('service')
local config = require('config')

local rows = config.get('farm.rows')
service.on('reload', function() rows = config.get('farm.rows') end)
service.on('stop', function() print('stopping after this row') end)
```

## off {#off}

```lua
local service = require('service')

local function onStop() print('stopping') end
service.on('stop', onStop)
service.off('stop', onStop)
```
