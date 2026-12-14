<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# gps

## GPS_PORT {#GPS_PORT}

```lua
local dgram = require('dgram')
local gps = require('gps')

local socket = dgram.createSocket('udp4')
socket:bind(gps.GPS_PORT)   -- what a GPS host listens on
```

## locate {#locate}

```lua
local gps = require('gps/async')

local position = gps.locate({ timeout = 2 })   -- a geometry point
if position == nil then
    io.stderr:write('No GPS fix: are four hosts in range?\n')
else
    print(('I am at %d %d %d'):format(math.floor(position.x), math.floor(position.y), math.floor(position.z)))
end
```
