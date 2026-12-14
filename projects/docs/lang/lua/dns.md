<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dns

## lookup {#lookup}

```lua
local dns = require('dns')

dns.lookup('gate', function(err, address)
    if err then print(err.message) else print('gate is computer ' .. address) end
end)
```

## resolve {#resolve}

```lua
local dns = require('dns')

local ids = dns.resolve('mill', { all = true, timeout = 2 })   -- waits in the task
print(table.concat(ids, ', '))
```

## promises {#promises}

```lua
local dns = require('dns')

print(dns.async.lookup('gate').address)   -- the same module as require('dns/async')
```
