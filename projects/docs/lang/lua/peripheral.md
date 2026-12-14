<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# peripheral

## Introduction {#_intro}

```lua
local peripheral = require('peripheral')

local cell = peripheral.find('energy_storage')[1]
local machine = peripheral.find('energy_storage', function(device) return device.id ~= cell.id end)[1]
cell:pushEnergy(machine.id, 1000)

local chest = peripheral.wrap('/dev/chest0')
print(chest:getItemDetail(1).name)   -- slots count from 1 in Lua
```

## list {#list}

```lua
local peripheral = require('peripheral')

for _, device in ipairs(peripheral.list()) do
    print(device.id .. ': ' .. table.concat(device.types, ', '))
end
```

## get {#get}

```lua
local peripheral = require('peripheral')

local monitor = peripheral.get('/dev/monitor0')
if monitor then print(monitor.id, monitor.uuid) end
```

## wrap {#wrap}

```lua
local peripheral = require('peripheral')

local modem = peripheral.wrap('back')
if modem then modem:open(42) end
```

## find {#find}

```lua
local peripheral = require('peripheral')

for _, speaker in ipairs(peripheral.find('speaker')) do
    speaker:playNote('harp')
end
```

## on {#on}

```lua
local peripheral = require('peripheral')

peripheral.on('attach', function(device)
    print('attached ' .. device.id .. ' as ' .. device.path)
end)
```

## once {#once}

```lua
local peripheral = require('peripheral')

peripheral.once('detach', function(device) print(device.id .. ' went') end)
```

## off {#off}

```lua
local peripheral = require('peripheral')

local function onAttach(device) print(device.id) end
peripheral.on('attach', onAttach)
peripheral.off('attach', onAttach)
```

## getNames {#getNames}

```lua
local peripheral = require('peripheral')

for _, id in ipairs(peripheral.getNames()) do print(id) end
```

## getDeviceOn {#getDeviceOn}

```lua
local peripheral = require('peripheral')

print(peripheral.getDeviceOn('left'))   -- e.g. monitor_3, or nil
```

## getUuid {#getUuid}

```lua
local peripheral = require('peripheral')

print(peripheral.getUuid('monitor_3'))
```

## isPresent {#isPresent}

```lua
local peripheral = require('peripheral')

if not peripheral.isPresent('/dev/drive0') then print('no drive') end
```

## getType {#getType}

```lua
local peripheral = require('peripheral')

local types = peripheral.getType('left')
if types then print(types[1]) end
```

## hasType {#hasType}

```lua
local peripheral = require('peripheral')

print(peripheral.hasType('top', 'inventory'))
```

## getMethods {#getMethods}

```lua
local peripheral = require('peripheral')

print(table.concat(peripheral.getMethods('top') or {}, ', '))
```

## call {#call}

```lua
local peripheral = require('peripheral')

peripheral.call('/dev/monitor0', 'setTextScale', 2)
local async = require('peripheral/async')
print(async.call('/dev/chest0', 'size'))   -- waits in the task
```

## DeviceInfo {#DeviceInfo}

```lua
local peripheral = require('peripheral')

local info = peripheral.get('left')   -- a DeviceInfo
if info then print(info.id, info.path) end
```

## IPeripheral {#IPeripheral}

```lua
local peripheral = require('peripheral')

local device = peripheral.wrap('left')   -- an IPeripheral with id, uuid and types
if device then print(device.type) end
```
