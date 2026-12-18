<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rednet

## CHANNEL_BROADCAST {#CHANNEL_BROADCAST}

```lua
local rednet = require('rednet')

-- A CC message to everyone names CHANNEL_BROADCAST as its recipient.
local sender, message = rednet.receive('news')
print(sender .. ' on ' .. rednet.CHANNEL_BROADCAST .. ': ' .. tostring(message))
```

## CHANNEL_REPEAT {#CHANNEL_REPEAT}

```lua
local peripheral = require('peripheral')
local rednet = require('rednet')

-- Every rednet message also goes out on the repeat channel: watch it on a modem.
local modem = peripheral.find('modem')[1]
modem:open(rednet.CHANNEL_REPEAT)
```

## MAX_ID_CHANNELS {#MAX_ID_CHANNELS}

```lua
local rednet = require('rednet')
local system = require('system')

-- The channel CC's rednet sends this computer's messages on.
print(system.getComputerID() % rednet.MAX_ID_CHANNELS)
```

## on {#on}

```lua
local rednet = require('rednet')

rednet.on('message', function(sender, message, protocol, distance)
    print(('%d (%s): %s'):format(sender, protocol or 'no protocol', tostring(message)))
end)
```

## off {#off}

```lua
local rednet = require('rednet')
local timer = require('timer')

local function log(sender, message) print(sender, message) end
rednet.on('message', log)
timer.after(60000, function() rednet.off('message', log) end)   -- listen for a minute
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
local rednet = require('rednet')

local server = rednet.lookup('chat', 'lobby')
if server ~= nil then rednet.send(server, { text = 'hello' }, 'chat') end
```

## broadcast {#broadcast}

```lua
local rednet = require('rednet')

rednet.broadcast({ alarm = 'creeper in the base' }, 'alarm')
```

## receive {#receive}

```lua
local rednet = require('rednet')

local sender, message = rednet.receive('chat', 5)   -- as CC's: sender, message, protocol, distance
if sender == nil then print('no answer within 5 seconds') else print(sender .. ': ' .. tostring(message)) end
```

## lookup {#lookup}

```lua
local rednet = require('rednet')

local lobby = rednet.lookup('chat', 'lobby')   -- the first host called lobby
local everyone = { rednet.lookup('chat') }     -- every chat host: several results, as CC's
print(lobby, table.concat(everyone, ', '))
```
