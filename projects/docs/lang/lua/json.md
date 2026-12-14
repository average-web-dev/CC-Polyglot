<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# json

## decode {#decode}

```lua
local json = require('json')

local config = json.decode('{"name": "base", "doors": [1, 2], "owner": null}')
print(config.name, #config.doors)   -- base  2
print(config.owner == json.null)    -- true

local ok, err = pcall(json.decode, '{"a": 1,}')
print(err.code, err.position)       -- ERR_JSON_PARSE  9
```

## encode {#encode}

```lua
local json = require('json')

print(json.encode({ name = 'base', doors = { 1, 2 } }))   -- {"doors":[1,2],"name":"base"}
print(json.encode({ 1, 2 }, { indent = 2 }))
```

## null {#null}

```lua
local json = require('json')

print(json.encode({ owner = json.null }))   -- {"owner":null}
```

## empty_array {#empty_array}

```lua
local json = require('json')

print(json.encode({ items = json.empty_array }))   -- {"items":[]}
print(json.encode({ items = {} }))                 -- {"items":{}}
```

## array_mt {#array_mt}

```lua
local json = require('json')

local items = setmetatable({}, json.array_mt)
print(json.encode(items))   -- []
print(getmetatable(json.decode('[]')) == json.array_mt)   -- true
```

## JsonEncodeOptions {#JsonEncodeOptions}

```lua
local json = require('json')

print(json.encode({ a = { 1 } }, { indent = '\t' }))
```
