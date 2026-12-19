<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# player

## size {#size}

```lua
local player = require('player')

print(player.size() .. ' slots')
```

## list {#list}

```lua
local player = require('player')

for slot, item in pairs(player.list()) do print(slot, item.count, item.name) end
```

## getItemDetail {#getItemDetail}

```lua
local player = require('player')

local tool = player.getItemDetail(player.getHands().main)
if tool and tool.durability and tool.durability < 0.1 then print('Your tool is nearly broken') end
```

## getHands {#getHands}

```lua
local player = require('player')

local hands = player.getHands()
print(hands.main, hands.off, hands.pocket)   -- slots count from 1: the offhand is 41
```

## inspect {#inspect}

```lua
local player = require('player')

local target = player.inspect()
if target and target.kind == 'block' then print(target.block.name, target.face)
elseif target then print('a ' .. target.entity.name) end
```

## getState {#getState}

```lua
local player = require('player')

local state = player.getState()   -- needs the player upgrade
if state.onFire then print('burning!') end
```

## chargeItem {#chargeItem}

```lua
local player = require('player')

print(player.chargeItem(41) .. ' FE into the offhand')   -- slots count from 1 in Lua
```

## dischargeItem {#dischargeItem}

```lua
local player = require('player')

print(player.dischargeItem(1, 1000) .. ' FE from the first hotbar slot')
```

## setAutoCharge {#setAutoCharge}

```lua
local player = require('player')

player.setAutoCharge(true)
```

## isAutoCharge {#isAutoCharge}

```lua
local player = require('player')

print(player.isAutoCharge() and 'charging the hands' or 'not charging')
```

## listContainer {#listContainer}

```lua
local player = require('player')

for slot, item in pairs(player.listContainer(10) or {}) do print(slot, item.count, item.name) end
```

## getContainerItemDetail {#getContainerItemDetail}

```lua
local player = require('player')

local item = player.getContainerItemDetail(10, 1)
print(item and item.displayName or 'empty')
```

## moveItem {#moveItem}

```lua
local player = require('player')

player.moveItem(10, 1)   -- slot 10 into the hotbar's first slot
```

## swapItems {#swapItems}

```lua
local player = require('player')

if player.getState().onFire then player.swapItems(21, 39) end   -- 39 is the chest slot
```

## dropItem {#dropItem}

```lua
local player = require('player')

print(('threw %d items'):format(player.dropItem(36, 16)))
```

## pushToContainer {#pushToContainer}

```lua
local player = require('player')

player.pushToContainer(10, 2)   -- slot 2 into the backpack in slot 10
```

## pullFromContainer {#pullFromContainer}

```lua
local player = require('player')

player.pullFromContainer(10, 1, 16, 2)
```

## getGrid {#getGrid}

```lua
local player = require('player')

local grid = player.getGrid()
if grid == nil then print('No crafting upgrade') end
```

## toGrid {#toGrid}

```lua
local player = require('player')

player.toGrid(10, 2, 1)   -- two planks from slot 10 above each other: sticks
player.toGrid(10, 5, 1)
player.craft()
```

## fromGrid {#fromGrid}

```lua
local player = require('player')

player.fromGrid(5, nil, 1)   -- the middle of the grid into the hotbar's first slot
```

## clearGrid {#clearGrid}

```lua
local player = require('player')

print(player.clearGrid() .. ' items back in the inventory')
```

## craft {#craft}

```lua
local player = require('player')

player.toGrid(10, 1)   -- a log: planks
player.craft()
```

## use {#use}

```lua
local player = require('player')

local target = player.inspect()
if target and target.entity and target.entity.name == 'minecraft:sheep' then player.use(6) end
player.use(3, { sneak = true })
```
