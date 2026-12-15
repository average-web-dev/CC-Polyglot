<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# snbt

## decode {#decode}

```lua
local snbt = require('snbt')

local item = snbt.decode('{id:"minecraft:stone",Count:3b,tag:{Damage:0}}')
print(item.id, item.Count, item.tag.Damage)   -- minecraft:stone 3 0

local ok, err = pcall(snbt.decode, '[1, 2b]')
print(err.code, err.position)   -- ERR_SNBT_SYNTAX 5
```

## encode {#encode}

```lua
local snbt = require('snbt')

print(snbt.encode({ id = 'minecraft:stone', Count = 3 }))   -- {Count:3,id:"minecraft:stone"}
print(snbt.encode({ 1, 2.5 }))   -- [1d,2.5d]: a list holds one number type
```

## byteArray {#byteArray}

```lua
local snbt = require('snbt')

print(snbt.encode(snbt.byteArray({ 1, 255 })))   -- [B;1b,-1b]
```

## intArray {#intArray}

```lua
local snbt = require('snbt')

print(snbt.encode(snbt.intArray({ 7, 8 })))   -- [I;7,8]
```

## longArray {#longArray}

```lua
local snbt = require('snbt')

print(snbt.encode(snbt.longArray({ 3 })))   -- [L;3L]
```

## SnbtArray {#SnbtArray}

```lua
local snbt = require('snbt')

local array = snbt.intArray({ 1, 2 })
print(array.kind, #array.values)   -- int 2
```
