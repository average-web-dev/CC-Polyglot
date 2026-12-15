<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

## equipModule {#equipModule}

```lua
local pocket = require('pocket')

local name, err = pocket.equipModule()   -- the first module in the inventory into the first free slot
if not name then print(err) else print('plugged in ' .. name) end
```

## unequipModule {#unequipModule}

```lua
local pocket = require('pocket')

pocket.unequipModule(1)   -- the module in the first slot back into the inventory
```

## getModules {#getModules}

```lua
local pocket = require('pocket')

for _, m in ipairs(pocket.getModules()) do print(m.slot, m.name, m.item.displayName) end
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
