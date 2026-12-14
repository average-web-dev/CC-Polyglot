<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rednet

## on {#on}

```lua
local rednet = require('rednet')

rednet.on('message', function(m)
    print(('%d (%s): %s'):format(m.sender, m.protocol or 'no protocol', tostring(m.message)))
end)
```

## off {#off}

```lua
local rednet = require('rednet')

local function log(m) print(m.sender, m.message) end
rednet.on('message', log)
setTimeout(function() rednet.off('message', log) end, 60000)   -- listen for a minute
```

## host {#host}

```lua
local rednet = require('rednet')

rednet.host('chat', 'lobby')   -- lookup('chat', 'lobby') now finds this computer
```

## unhost {#unhost}

```lua
local rednet = require('rednet')

rednet.host('chat', 'lobby')
process.on('exit', function() rednet.unhost('chat') end)
```

## send {#send}

```lua
local rednet = require('rednet/async')

local server = rednet.lookup('chat', 'lobby')
if server ~= nil then rednet.send(server, { text = 'hello' }, 'chat') end
```

## broadcast {#broadcast}

```lua
local rednet = require('rednet/async')

rednet.broadcast({ alarm = 'creeper in the base' }, 'alarm')
```

## receive {#receive}

```lua
local rednet = require('rednet/async')

local reply = rednet.receive({ protocol = 'chat', timeout = 5 })
if reply == nil then print('no answer within 5 seconds') else print(reply.sender .. ': ' .. tostring(reply.message)) end
```

## lookup {#lookup}

```lua
local rednet = require('rednet/async')

local lobby = rednet.lookup('chat', 'lobby')   -- the first host called lobby
local everyone = rednet.lookup('chat')         -- every chat host
print(lobby, table.concat(everyone, ', '))
```
