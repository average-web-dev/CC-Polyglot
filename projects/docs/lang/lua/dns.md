<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dns

## toip {#toip}

```lua
local dns = require('dns')

local id, err = dns.toip('gate')   -- waits for the network, if it must ask
if id == nil then print(err.message) else print('gate is computer ' .. id) end

local _, info = dns.toip('mill', { all = true, timeout = 2 })   -- every computer named mill
if info.ids then print(table.concat(info.ids, ', ')) end
```

## gethostname {#gethostname}

```lua
local dns = require('dns')

print(dns.gethostname())   -- /etc/hostname, else the label or computer-<id>
```

## promises {#promises}

```lua
local dns = require('dns')

print(dns.async.toip('gate'))   -- the same module as require('dns/async')
```
