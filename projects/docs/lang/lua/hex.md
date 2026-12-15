<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# hex

## encode {#encode}

```lua
local hex = require('hex')

print(hex.encode('\0\1\171\255'))   -- 0001abff
```

## decode {#decode}

```lua
local hex = require('hex')

local bytes, err = hex.decode('abc')
if not bytes then print(err.code) end   -- ERR_INVALID_HEX
```
