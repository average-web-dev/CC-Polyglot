<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dgram

## createSocket {#createSocket}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4', function(message, rinfo)
    print(('from computer %s: %s'):format(rinfo.address, tostring(message)))
end)
socket:bind(5000)
```

## BROADCAST {#BROADCAST}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:setBroadcast(true)
socket:send('anyone there?', 5000, dgram.BROADCAST, function() socket:close() end)
```

## Socket {#Socket}

```lua
local dgram = require('dgram')

local socket = dgram.Socket.new({ type = 'udp4' })
socket:bind(5000)
```

## Socket.on {#Socket.on}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:on('message', function(message, rinfo)
    socket:send({ pong = message }, rinfo.port, rinfo.address)   -- answer the sender
end)
socket:on('listening', function() print('listening on ' .. socket:address().port) end)
socket:bind(7)
```

## Socket.once {#Socket.once}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:once('message', function(message)
    print('first message: ' .. tostring(message))
    socket:close()
end)
socket:bind(5000)
```

## Socket.bind {#Socket.bind}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:bind(0, function() print('got port ' .. socket:address().port) end)   -- a free port
```

## Socket.send {#Socket.send}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:send({ cmd = 'open', door = 2 }, 5000, 'gate', function(err, bytes)
    if err then print('not sent: ' .. err.message) else print(bytes .. ' bytes sent') end
    socket:close()
end)
```

## Socket.address {#Socket.address}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:bind(0, function()
    local here = socket:address()
    print(('computer %s, port %d'):format(here.address, here.port))
end)
```

## Socket.close {#Socket.close}

```lua
local dgram = require('dgram')
local timer = require('timer')

local socket = dgram.createSocket('udp4')
socket:bind(5000)
timer.after(10000, function() socket:close(function() print('closed') end) end)
```

## Socket.setBroadcast {#Socket.setBroadcast}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:setBroadcast(true)
socket:send({ hello = 'everyone' }, 5000, dgram.BROADCAST)
```

## Socket.setTTL {#Socket.setTTL}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:setTTL(0)   -- only the modems in range, no repeaters
socket:send('near only', 5000, '7')
```

## Socket.ref {#Socket.ref}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:bind(5000)
socket:unref()
-- … later, while waiting for an answer, keep the program alive again:
socket:ref()
```

## Socket.unref {#Socket.unref}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:on('message', function(message) print(message) end)
socket:bind(5000)
socket:unref()   -- listens while the program runs, but does not keep it alive
```

## Socket.hasRef {#Socket.hasRef}

```lua
local dgram = require('dgram')

local socket = dgram.createSocket('udp4')
socket:bind(5000)
print(socket:hasRef())   -- true: the bound socket keeps the program alive
```
