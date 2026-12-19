<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

## Introduction {#_intro}

```lua
local turtle = require('turtle')

local ok, err = pcall(turtle.forward)
if not ok then
    if err.code ~= 'ERR_TURTLE_OBSTRUCTED' then error(err, 0) end
    turtle.attack()
end
turtle.equip('right', 1)                 -- a bucket into the right hand (slots count from 1 in Lua)
turtle.use()                             -- fill it from the water in front
turtle.equip('right', 2)                 -- a block (the water bucket goes into slot 2)
turtle.use('right', { sneak = true })    -- place it against the chest behind the empty space in front
turtle.unequip('left')
turtle.dig('left', { force = true })     -- break the glass in front by hand, without drops

-- turtle/async waits in a task: the process's other tasks go on while the turtle works.
local async = require('async')
local turtleAsync = require('turtle/async')
async.run(function() turtleAsync.forward() end)
```

## absorbUntil {#absorbUntil}

```lua
local turtle = require('turtle')

local got = turtle.absorbUntil('back', 100000)   -- from the energy cell behind
print('absorbed ' .. got .. ' FE')
```

## transferUntil {#transferUntil}

```lua
local turtle = require('turtle')

turtle.transferUntil('front', 50000)   -- charge the machine in front
```

## chargeToFull {#chargeToFull}

```lua
local turtle = require('turtle')

if turtle.getEnergy() < turtle.getEnergyCapacity() / 2 then turtle.chargeToFull('bottom') end
```

## drainEmpty {#drainEmpty}

```lua
local turtle = require('turtle')

print('gave back ' .. turtle.drainEmpty('back') .. ' FE')
```

## forward {#forward}

```lua
local turtle = require('turtle')

for _ = 1, 10 do
    while turtle.detect() do turtle.dig() end
    turtle.forward()   -- raises ERR_TURTLE_OBSTRUCTED if a mob stands there
end
```

## back {#back}

```lua
local turtle = require('turtle')

if not pcall(turtle.back) then
    turtle.turnLeft()
    turtle.turnLeft()
    turtle.dig()
    turtle.forward()
end
```

## up {#up}

```lua
local turtle = require('turtle')

while turtle.detectUp() do turtle.digUp() end
turtle.up()
```

## down {#down}

```lua
local turtle = require('turtle')

local depth = 0
while not turtle.detectDown() do
    turtle.down()
    depth = depth + 1
end
print('landed ' .. depth .. ' blocks lower')
```

## turnLeft {#turnLeft}

```lua
local turtle = require('turtle')

turtle.turnLeft()
turtle.forward()
```

## turnRight {#turnRight}

```lua
local turtle = require('turtle')

for _ = 1, 4 do turtle.turnRight() end   -- a full turn
```

## getFacing {#getFacing}

```lua
local turtle = require('turtle')

local facing = turtle.getFacing()   -- needs a compass or a wireless modem equipped
print(facing.z == -1 and 'north' or facing.z == 1 and 'south' or facing.x == 1 and 'east' or 'west')
```

## dig {#dig}

```lua
local turtle = require('turtle')

if not turtle.dig() then print('nothing to dig') end
```

## digUp {#digUp}

```lua
local turtle = require('turtle')

while turtle.digUp() do end   -- gravel keeps falling
```

## digDown {#digDown}

```lua
local turtle = require('turtle')

turtle.digDown('right')   -- with the item in the right hand
```

## use {#use}

```lua
local turtle = require('turtle')

turtle.equip('right', 1)   -- seeds
turtle.use()               -- plant them on the farmland in front
```

## useUp {#useUp}

```lua
local turtle = require('turtle')

turtle.useUp()   -- flip the lever above
```

## useDown {#useDown}

```lua
local turtle = require('turtle')

turtle.useDown('left', { ticks = 40 })   -- hold the item for two seconds
```

## drop {#drop}

```lua
local turtle = require('turtle')

turtle.select(1)
turtle.drop(16)   -- 16 items into the chest in front
```

## dropUp {#dropUp}

```lua
local turtle = require('turtle')

for slot = 1, turtle.getInventorySize() do
    turtle.select(slot)
    turtle.dropUp()
end
```

## dropDown {#dropDown}

```lua
local turtle = require('turtle')

turtle.select(6)
print('dropped ' .. turtle.dropDown() .. ' items')
```

## select {#select}

```lua
local turtle = require('turtle')

turtle.select(9)   -- slots count from 1 in Lua: the last of a normal turtle's 9
```

## getItemCount {#getItemCount}

```lua
local turtle = require('turtle')

local total = 0
for slot = 1, turtle.getInventorySize() do total = total + turtle.getItemCount(slot) end
print(total .. ' items')
```

## getItemSpace {#getItemSpace}

```lua
local turtle = require('turtle')

if turtle.getItemSpace(1) == 0 then print('slot 1 is full') end
```

## detect {#detect}

```lua
local turtle = require('turtle')

if turtle.detect() then print('a block in front') end
```

## detectUp {#detectUp}

```lua
local turtle = require('turtle')

print(turtle.detectUp() and 'roof' or 'open sky')
```

## detectDown {#detectDown}

```lua
local turtle = require('turtle')

while not turtle.detectDown() do turtle.down() end
```

## compare {#compare}

```lua
local turtle = require('turtle')

turtle.select(1)   -- a block of the kind we want
if turtle.compare() then turtle.dig() end
```

## compareUp {#compareUp}

```lua
local turtle = require('turtle')

turtle.select(1)
if not turtle.compareUp() then turtle.digUp() end
```

## compareDown {#compareDown}

```lua
local turtle = require('turtle')

turtle.select(1)   -- stone
print(turtle.compareDown() and 'standing on stone' or 'something else')
```

## attack {#attack}

```lua
local turtle = require('turtle')

while turtle.attack() do end   -- until nothing is left to hit
```

## attackUp {#attackUp}

```lua
local turtle = require('turtle')

turtle.attackUp()
```

## attackDown {#attackDown}

```lua
local turtle = require('turtle')

turtle.attackDown('left')
```

## suck {#suck}

```lua
local turtle = require('turtle')

turtle.select(1)
print('took ' .. turtle.suck(32) .. ' items')   -- from the chest in front
```

## suckUp {#suckUp}

```lua
local turtle = require('turtle')

while turtle.suckUp() > 0 do end   -- empty the chest above
```

## suckDown {#suckDown}

```lua
local turtle = require('turtle')

turtle.suckDown()   -- pick up the items lying below
```

## getEnergy {#getEnergy}

```lua
local turtle = require('turtle')

print(turtle.getEnergy() .. ' FE: ' .. math.floor(turtle.getEnergy() / turtle.getEnergyPerMovement()) .. ' moves')
```

## isEnergyNeeded {#isEnergyNeeded}

```lua
local turtle = require('turtle')

if turtle.isEnergyNeeded() and turtle.getEnergy() < 1000 then io.stderr:write('refuel me\n') end
```

## burn {#burn}

```lua
local turtle = require('turtle')
local system = require('system')

turtle.select(1)
turtle.fillBurner(1)
print('The coal gives ' .. turtle.burn() .. ' FE.')
system.once('turtle_burnt', function(fuel, energy) print(fuel .. ' gave ' .. energy .. ' FE.') end)
```

## fillBurner {#fillBurner}

```lua
local turtle = require('turtle')

for slot = 1, turtle.getInventorySize() do
    turtle.select(slot)
    pcall(turtle.fillBurner)   -- the whole stack, if it burns and the burner takes it
end
```

## emptyBurner {#emptyBurner}

```lua
local turtle = require('turtle')

turtle.select(turtle.getInventorySize())
print('Took ' .. turtle.emptyBurner() .. ' items out of the burner.')
```

## getBurner {#getBurner}

```lua
local turtle = require('turtle')

local burner = turtle.getBurner()
if burner.burning then
    print(burner.fuel .. ' burns for ' .. burner.ticksLeft .. ' more ticks.')
elseif burner.item == nil then
    print('The burner is empty.')
else
    print('The burner holds ' .. burner.item.count .. ' x ' .. burner.item.name .. '.')
end
```

## setBurnerMode {#setBurnerMode}

```lua
local turtle = require('turtle')

turtle.select(1)   -- a charged battery
turtle.fillBurner(1)
turtle.setBurnerMode('discharge')   -- charges the turtle from it, tick by tick
```

## compareTo {#compareTo}

```lua
local turtle = require('turtle')

turtle.select(1)
for slot = 2, turtle.getInventorySize() do
    if turtle.compareTo(slot) then turtle.transferTo(slot) end   -- stack equal items together
end
```

## transferTo {#transferTo}

```lua
local turtle = require('turtle')

turtle.select(1)
turtle.transferTo(turtle.getInventorySize(), 8)   -- move 8 items to the last slot
```

## getInventorySize {#getInventorySize}

```lua
local turtle = require('turtle')

local free = 0
for slot = 1, turtle.getInventorySize() do
    if turtle.getItemCount(slot) == 0 then free = free + 1 end
end
print(free .. ' of ' .. turtle.getInventorySize() .. ' slots are free')
```

## getSelectedSlot {#getSelectedSlot}

```lua
local turtle = require('turtle')

local before = turtle.getSelectedSlot()
turtle.select(4)
turtle.drop()
turtle.select(before)
```

## getEnergyCapacity {#getEnergyCapacity}

```lua
local turtle = require('turtle')

print(math.floor(100 * turtle.getEnergy() / turtle.getEnergyCapacity() + 0.5) .. ' % full')
```

## getEnergyPerMovement {#getEnergyPerMovement}

```lua
local turtle = require('turtle')

print(math.floor(turtle.getEnergy() / turtle.getEnergyPerMovement()) .. ' moves left')
```

## setChargeRate {#setChargeRate}

```lua
local turtle = require('turtle')

turtle.setChargeRate('back', 2000)   -- accept 2000 FE/t from a cable behind
```

## getChargeRate {#getChargeRate}

```lua
local turtle = require('turtle')

print(turtle.getChargeRate('back'))
```

## setDischargeRate {#setDischargeRate}

```lua
local turtle = require('turtle')

turtle.setDischargeRate('bottom', 500)   -- let the machine below draw 500 FE/t
```

## getDischargeRate {#getDischargeRate}

```lua
local turtle = require('turtle')

print(turtle.getDischargeRate('bottom'))
```

## getMaxChargeRate {#getMaxChargeRate}

```lua
local turtle = require('turtle')

turtle.setChargeRate('back', turtle.getMaxChargeRate())   -- as fast as the server allows
```

## getMaxDischargeRate {#getMaxDischargeRate}

```lua
local turtle = require('turtle')

print('at most ' .. turtle.getMaxDischargeRate() .. ' FE/t out')
```

## transferEnergy {#transferEnergy}

```lua
local turtle = require('turtle')

print(turtle.transferEnergy('front', 10000))   -- once, as much as fits
```

## absorbEnergy {#absorbEnergy}

```lua
local turtle = require('turtle')

print('got ' .. turtle.absorbEnergy('back', 10000) .. ' FE')
```

## equipModule {#equipModule}

```lua
local peripheral = require('peripheral')
local turtle = require('turtle')

turtle.select(2)   -- a wireless modem
local name = turtle.equipModule()
local modem = peripheral.wrap(name)   -- the module's device, on no side
print('plugged in ' .. name .. ': ' .. modem.type)
```

## unequipModule {#unequipModule}

```lua
local turtle = require('turtle')

turtle.select(3)   -- an empty slot for it
if not turtle.unequipModule(1) then print('module slot 1 is empty') end
```

## getModules {#getModules}

```lua
local turtle = require('turtle')

for _, module in ipairs(turtle.getModules()) do
    print(module.slot .. ': ' .. module.item.displayName .. ' (' .. (module.name or 'no device') .. ')')
end
```

## equip {#equip}

```lua
local turtle = require('turtle')

turtle.equip('left', 1)                  -- a pickaxe from slot 1 into the left hand
local torch = turtle.equip('right', 2)   -- torches into the right hand
print('holding ' .. (torch and torch.count or 0) .. ' torches')
```

## unequip {#unequip}

```lua
local turtle = require('turtle')

turtle.select(turtle.getInventorySize())
if turtle.unequip('right') then print('the right hand is empty now') end
```

## getHand {#getHand}

```lua
local turtle = require('turtle')

local tool = turtle.getHand('left')
if tool and tool.damage and tool.maxDamage and tool.damage > tool.maxDamage - 10 then
    print('the ' .. tool.displayName .. ' is nearly worn out')
end
```

## hasHands {#hasHands}

```lua
local turtle = require('turtle')

if not turtle.hasHands() then io.stderr:write('this turtle needs the mechanical hand upgrade\n') end
```

## hasCrafting {#hasCrafting}

```lua
local turtle = require('turtle')

if not turtle.hasCrafting() then io.stderr:write('this turtle needs the crafting upgrade\n') end
```

## getGrid {#getGrid}

```lua
local turtle = require('turtle')

for slot, item in pairs(turtle.getGrid() or {}) do print(slot .. ': ' .. item.count .. ' x ' .. item.name) end
```

## toGrid {#toGrid}

```lua
local turtle = require('turtle')

-- Planks from the selected slot: one into the middle and one below it.
turtle.toGrid(5, 1)
turtle.toGrid(8, 1)
```

## fromGrid {#fromGrid}

```lua
local turtle = require('turtle')

local moved = turtle.fromGrid(5)
print(moved .. ' items back from the middle')
```

## clearGrid {#clearGrid}

```lua
local turtle = require('turtle')

print(turtle.clearGrid() .. ' items back in the inventory')
```

## craft {#craft}

```lua
local turtle = require('turtle')

turtle.toGrid(5, 1)
turtle.toGrid(8, 1)
turtle.craft()
```

## isMiningTool {#isMiningTool}

```lua
local turtle = require('turtle')

local side = turtle.isMiningTool('left') and 'left' or 'right'
for slot = 1, turtle.getInventorySize() do
    if turtle.isMiningTool(slot) then print('a spare pickaxe in slot ' .. slot) end
end
turtle.dig(side)
```

## isTool {#isTool}

```lua
local turtle = require('turtle')

if not turtle.isTool('left') and not turtle.isTool('right') then io.stderr:write('put a tool into a hand first\n') end
```

## inspect {#inspect}

```lua
local turtle = require('turtle')

local block = turtle.inspect()
if block and block.tags and block.tags['minecraft:logs'] then turtle.dig() end
```

## inspectUp {#inspectUp}

```lua
local turtle = require('turtle')

local above = turtle.inspectUp()
print(above and above.name or 'air')
```

## inspectDown {#inspectDown}

```lua
local turtle = require('turtle')

local below = turtle.inspectDown()
if below and below.name == 'minecraft:wheat' and below.state.age == 7 then turtle.digDown() end   -- ripe
```

## inspectEntity {#inspectEntity}

```lua
local turtle = require('turtle')

local front = turtle.inspectEntity()
if front and front.name == 'minecraft:sheep' then turtle.attack() end   -- shears shear it
```

## inspectEntityUp {#inspectEntityUp}

```lua
local turtle = require('turtle')

local above = turtle.inspectEntityUp()
print(above and above.name or 'nothing above')
```

## inspectEntityDown {#inspectEntityDown}

```lua
local turtle = require('turtle')

local below = turtle.inspectEntityDown()
if below and below.health ~= nil then print(below.name .. ': ' .. below.health .. ' health') end
```

## getItemDetail {#getItemDetail}

```lua
local turtle = require('turtle')

local item = turtle.getItemDetail(1)
if item then print(item.count .. ' x ' .. item.name) end
local detailed = turtle.getItemDetail(1, true)   -- also components and the tooltip
print(detailed and detailed.displayName)
```
