<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# devices/turtle

## getUpgrades {#getUpgrades}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local upgrades = other:getUpgrades()
for slot, item in pairs(upgrades.items) do print(slot .. ' of ' .. upgrades.size .. ': ' .. item.name) end
```

## getModules {#getModules}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
for slot, item in pairs(other:getModules().items) do print('module ' .. slot .. ': ' .. item.name) end
```

## getHands {#getHands}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local hands = other:getHands()
if hands == nil then
    print('no hands')
else
    print('right: ' .. (hands.right and hands.right.name or 'empty') .. ', left: ' .. (hands.left and hands.left.name or 'empty'))
end
```

## getBurner {#getBurner}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local burner = other:getBurner()
print(burner.item and burner.item.name or 'the burner is empty')
```

## getGrid {#getGrid}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local grid = other:getGrid()
if grid == nil then
    print('no crafting grid')
else
    for slot, item in pairs(grid.items) do print('grid slot ' .. slot .. ': ' .. item.name) end
end
```

## pushUpgrade {#pushUpgrade}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
if other:pushUpgrade(1, chest.id) == 0 then print('no upgrade in slot 1, or the chest is full') end
```

## pullUpgrade {#pullUpgrade}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pullUpgrade(chest.id, 1)   -- the upgrade in the chest's first slot, into the first free upgrade slot
```

## pushModule {#pushModule}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pushModule(2, chest.id)   -- the turtle's second module into the chest
```

## pullModule {#pullModule}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pullModule(chest.id, 4, 1)   -- a modem from the chest's slot 4 into module slot 1
```

## pushHand {#pushHand}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pushHand('left', chest.id)   -- the worn pickaxe into the chest
```

## pullHand {#pullHand}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pullHand(chest.id, 1, 'right', 32)   -- 32 torches from the chest's slot 1 into the right hand
```

## pushGrid {#pushGrid}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pushGrid(5, chest.id)   -- the middle of the grid into the chest
```

## pullGrid {#pullGrid}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pullGrid(chest.id, 1, 5, 1)   -- one item from the chest's first slot into the middle of the grid
```

## pushBurner {#pushBurner}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
print('took ' .. other:pushBurner(chest.id) .. ' items out of the burner')
```

## pullBurner {#pullBurner}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
local chest = peripheral.find('minecraft:chest')[1]
other:pullBurner(chest.id, 1, 16)   -- up to 16 coal from the chest's first slot
```

## turnOn {#turnOn}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
if not other:isOn() then other:turnOn() end
```

## shutdown {#shutdown}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
other:shutdown()
```

## reboot {#reboot}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
other:reboot()
```

## getID {#getID}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
print('turtle #' .. other:getID())
```

## isOn {#isOn}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
print(other:isOn() and 'running' or 'off')
```

## getLabel {#getLabel}

```lua
local peripheral = require('peripheral')

local other = peripheral.find('turtle')[1]
print(other:getLabel() or 'no label')
```
