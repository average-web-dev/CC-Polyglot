<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# gps

## CHANNEL_GPS {#CHANNEL_GPS}

```lua
local peripheral = require('peripheral')
local gps = require('gps')

-- Ask the hosts in range by hand, as CC's gps does: they answer on the reply channel.
local modem = peripheral.find('modem')[1]
modem:open(gps.CHANNEL_GPS)
modem:transmit(gps.CHANNEL_GPS, gps.CHANNEL_GPS, 'PING')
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
