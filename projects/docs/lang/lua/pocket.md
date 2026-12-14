<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

## equip {#equip}

```lua
local pocket = require('pocket')

local ok, err = pocket.equip('bottom')   -- the selected item into the bottom slot
if not ok then print(err) end
```

## unequip {#unequip}

```lua
local pocket = require('pocket')

pocket.unequip()   -- the top slot's upgrade back into the inventory
```

## getEnergy {#getEnergy}

```lua
local pocket = require('pocket')

print(('energy %d / %d FE'):format(pocket.getEnergy(), pocket.getEnergyCapacity()))
```

## getEnergyCapacity {#getEnergyCapacity}

```lua
local pocket = require('pocket')

if pocket.getEnergyCapacity() == 0 then print('no battery equipped') end
```

## getFacing {#getFacing}

```lua
local pocket = require('pocket')

local facing = pocket.getFacing()   -- needs a compass or a wireless modem
print(facing.yaw, facing.pitch)
```

## inspect {#inspect}

```lua
local pocket = require('pocket')

local target = pocket.inspect()
if target and target.kind == 'block' then print(target.block.name, target.face)
elseif target then print('a ' .. target.entity.name) end
```

## registerAction {#registerAction}

```lua
local pocket = require('pocket')

local system = require('system')

pocket.registerAction(1, 'Lights')   -- actions are numbered 1-4 in every language
system.on('pocket_action', function(action, label) print(label .. ' pressed') end)
```

## unregisterAction {#unregisterAction}

```lua
local pocket = require('pocket')

pocket.unregisterAction(1)
```

## getActions {#getActions}

```lua
local pocket = require('pocket')

for _, a in ipairs(pocket.getActions()) do print(a.action, a.label, a.active) end
```
