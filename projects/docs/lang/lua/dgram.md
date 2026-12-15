<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dgram

## udp {#udp}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
assert(udp:setsockname(5000))
while true do
    local message, address, port = udp:receivefrom()
    if not message then break end
    print(('from computer %s:%d: %s'):format(address, port, tostring(message)))
end
```

## BROADCAST {#BROADCAST}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setoption('broadcast', true)
udp:sendto('anyone there?', dgram.BROADCAST, 5000)
udp:close()
```

## Socket {#Socket}

```lua
local dgram = require('dgram')

local udp = dgram.udp()   -- a dgram.Socket
udp:settimeout(5)
```

## Socket.setsockname {#Socket.setsockname}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
local ok, err = udp:setsockname(5000)
if not ok then print('cannot listen: ' .. err.code) end   -- EADDRINUSE, ENOBUFS
```

## Socket.getsockname {#Socket.getsockname}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setsockname(0)   -- a free port
local address, port = udp:getsockname()
print(('listening on %s:%d'):format(address, port))
```

## Socket.sendto {#Socket.sendto}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
local size, err = udp:sendto({ kind = 'ping', at = os.time() }, 'base', 5000)   -- a hostname or an id
if not size then print('not sent: ' .. err.code) end
```

## Socket.receivefrom {#Socket.receivefrom}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setsockname(5000)
local message, address, port, info = udp:receivefrom(10)
if message then
    print(address, port, message, info.distance)
    udp:sendto('pong', address, port)
else
    print(address.code)   -- ETIMEDOUT
end
```

## Socket.settimeout {#Socket.settimeout}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setsockname(5000)
udp:settimeout(0)   -- receivefrom only takes what is queued
local message = udp:receivefrom()
```

## Socket.setoption {#Socket.setoption}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setoption('reuseaddr', true)   -- before setsockname
udp:setoption('ttl', 0)            -- only the modems in range
udp:setsockname(5000)
```

## Socket.close {#Socket.close}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setsockname(5000)
udp:close()   -- the port is free again
```

## RemoteInfo {#RemoteInfo}

```lua
local dgram = require('dgram')

local udp = dgram.udp()
udp:setsockname(5000)
local message, address, port, info = udp:receivefrom()
if message then
    print(info.size, info.distance or 'far', info.broadcast)
end
```
