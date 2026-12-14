<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# base64

## encode {#encode}

```lua
local base64 = require('base64')

print(base64.encode('hello'))                    -- aGVsbG8=
print(base64.encode('\255\254', { url = true }))   -- __4=
```

## decode {#decode}

```lua
local base64 = require('base64')

local bytes = assert(base64.decode('aGVsbG8='))
print(bytes)                                  -- hello
print(base64.decode('not base64!'))           -- nil  Error: ...
```

## Base64Options {#Base64Options}

```lua
local base64 = require('base64')

local token = base64.encode('\1\2\3\4', { url = true, padding = false })
print(token, #assert(base64.decode(token, { url = true })))   -- AQIDBA  4
```
