<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

## Introduction {#_intro}

```ts
import turtle from 'turtle';

try {
    turtle.forward();
} catch (e) {
    if ((e as { code?: string }).code !== 'ERR_TURTLE_OBSTRUCTED') throw e;
    turtle.attack();
}
```

```ts
import turtle from 'turtle';

turtle.equip('right', 0);                      // a bucket into the right hand
turtle.use();                                  // fill it from the water in front
turtle.equip('right', 1);                      // a block (the water bucket goes into slot 1)
turtle.use('right', { sneak: true });          // place it against the chest behind the empty space in front
turtle.equip('left', 2);                       // a brush, with suspicious sand in front
turtle.use('left');                            // brush until it is done
turtle.unequip('left');
turtle.dig('left', { force: true });           // break the glass in front by hand, without drops
```

```ts
import system from 'system';

system.on('turtle_tool_broken', (hand, item) => console.log(`The tool in the ${hand} hand (${item}) broke`));
```

## absorbUntil {#absorbUntil}

```ts
import turtle from 'turtle';

const got = turtle.absorbUntil('back', 100_000);   // from the energy cell behind
console.log(`absorbed ${got} FE`);
```

## transferUntil {#transferUntil}

```ts
import turtle from 'turtle';

turtle.transferUntil('front', 50_000);   // charge the machine in front
```

## chargeToFull {#chargeToFull}

```ts
import turtle from 'turtle';

if (turtle.getEnergy() < turtle.getEnergyCapacity() / 2) turtle.chargeToFull('bottom');
```

## drainEmpty {#drainEmpty}

```ts
import turtle from 'turtle';

console.log(`gave back ${turtle.drainEmpty('back')} FE`);
```

## forward {#forward}

```ts
import turtle from 'turtle';

for (let i = 0; i < 10; i++) {
    while (turtle.detect()) turtle.dig();
    turtle.forward();   // throws ERR_TURTLE_OBSTRUCTED if a mob stands there
}
```

## back {#back}

```ts
import turtle from 'turtle';

try {
    turtle.back();
} catch {
    turtle.turnLeft();
    turtle.turnLeft();
    turtle.dig();
    turtle.forward();
}
```

## up {#up}

```ts
import turtle from 'turtle';

while (turtle.detectUp()) turtle.digUp();
turtle.up();
```

## down {#down}

```ts
import turtle from 'turtle';

let depth = 0;
while (!turtle.detectDown()) {
    turtle.down();
    depth++;
}
console.log(`landed ${depth} blocks lower`);
```

## turnLeft {#turnLeft}

```ts
import turtle from 'turtle';

turtle.turnLeft();
turtle.forward();
```

## turnRight {#turnRight}

```ts
import turtle from 'turtle';

for (let i = 0; i < 4; i++) turtle.turnRight();   // a full turn
```

## getFacing {#getFacing}

```ts
import turtle from 'turtle';

const { x, z } = turtle.getFacing();   // needs a compass or a wireless modem equipped
console.log(z === -1 ? 'north' : z === 1 ? 'south' : x === 1 ? 'east' : 'west');
```

## dig {#dig}

```ts
import turtle from 'turtle';

if (!turtle.dig()) console.log('nothing to dig');
```

## digUp {#digUp}

```ts
import turtle from 'turtle';

while (turtle.digUp()) {}   // gravel keeps falling
```

## digDown {#digDown}

```ts
import turtle from 'turtle';

turtle.digDown('right');   // with the item in the right hand
```

## use {#use}

```ts
import turtle from 'turtle';

turtle.equip('right', 0);   // seeds
turtle.use();               // plant them on the farmland in front
```

## useUp {#useUp}

```ts
import turtle from 'turtle';

turtle.useUp();   // flip the lever above
```

## useDown {#useDown}

```ts
import turtle from 'turtle';

turtle.useDown('left', { ticks: 40 });   // hold the item for two seconds
```

## drop {#drop}

```ts
import turtle from 'turtle';

turtle.select(0);
turtle.drop(16);   // 16 items into the chest in front
```

## dropUp {#dropUp}

```ts
import turtle from 'turtle';

for (let slot = 0; slot < turtle.getInventorySize(); slot++) {
    turtle.select(slot);
    turtle.dropUp();
}
```

## dropDown {#dropDown}

```ts
import turtle from 'turtle';

turtle.select(5);
console.log(`dropped ${turtle.dropDown()} items`);
```

## select {#select}

```ts
import turtle from 'turtle';

turtle.select(8);   // slots count from 0: the last of a normal turtle's 9
```

## getItemCount {#getItemCount}

```ts
import turtle from 'turtle';

let total = 0;
for (let slot = 0; slot < turtle.getInventorySize(); slot++) total += turtle.getItemCount(slot);
console.log(`${total} items`);
```

## getItemSpace {#getItemSpace}

```ts
import turtle from 'turtle';

if (turtle.getItemSpace(0) === 0) console.log('slot 0 is full');
```

## detect {#detect}

```ts
import turtle from 'turtle';

if (turtle.detect()) console.log('a block in front');
```

## detectUp {#detectUp}

```ts
import turtle from 'turtle';

console.log(turtle.detectUp() ? 'roof' : 'open sky');
```

## detectDown {#detectDown}

```ts
import turtle from 'turtle';

while (!turtle.detectDown()) turtle.down();
```

## compare {#compare}

```ts
import turtle from 'turtle';

turtle.select(0);   // a block of the kind we want
if (turtle.compare()) turtle.dig();
```

## compareUp {#compareUp}

```ts
import turtle from 'turtle';

turtle.select(0);
if (!turtle.compareUp()) turtle.digUp();
```

## compareDown {#compareDown}

```ts
import turtle from 'turtle';

turtle.select(0);   // stone
console.log(turtle.compareDown() ? 'standing on stone' : 'something else');
```

## attack {#attack}

```ts
import turtle from 'turtle';

while (turtle.attack()) {}   // until nothing is left to hit
```

## attackUp {#attackUp}

```ts
import turtle from 'turtle';

turtle.attackUp();
```

## attackDown {#attackDown}

```ts
import turtle from 'turtle';

turtle.attackDown('left');
```

## suck {#suck}

```ts
import turtle from 'turtle';

turtle.select(0);
const got = turtle.suck(32);   // from the chest in front
console.log(`took ${got} items`);
```

## suckUp {#suckUp}

```ts
import turtle from 'turtle';

while (turtle.suckUp() > 0) {}   // empty the chest above
```

## suckDown {#suckDown}

```ts
import turtle from 'turtle';

turtle.suckDown();   // pick up the items lying below
```

## getEnergy {#getEnergy}

```ts
import turtle from 'turtle';

console.log(`${turtle.getEnergy()} FE: ${Math.floor(turtle.getEnergy() / turtle.getEnergyPerMovement())} moves`);
```

## isEnergyNeeded {#isEnergyNeeded}

```ts
import turtle from 'turtle';

if (turtle.isEnergyNeeded() && turtle.getEnergy() < 1000) console.error('refuel me');
```

## burn {#burn}

```ts
import system from 'system';
import turtle from 'turtle';

turtle.select(0);
turtle.fillBurner(1);
console.log(`The coal gives ${turtle.burn()} FE.`);
system.once('turtle_burnt', (fuel, energy) => console.log(`${fuel} gave ${energy} FE.`));
```

## fillBurner {#fillBurner}

```ts
import turtle from 'turtle';

for (let slot = 0; slot < turtle.getInventorySize(); slot++) {
    turtle.select(slot);
    try {
        turtle.fillBurner();   // the whole stack, if it burns
    } catch {
        // not fuel, or the burner holds another item: leave it
    }
}
```

## emptyBurner {#emptyBurner}

```ts
import turtle from 'turtle';

turtle.select(turtle.getInventorySize() - 1);
const moved = turtle.emptyBurner();   // the empty bucket a lava bucket left, say
console.log(`Took ${moved} items out of the burner.`);
```

## getBurner {#getBurner}

```ts
import turtle from 'turtle';

const burner = turtle.getBurner();
if (burner.burning) console.log(`${burner.fuel} burns for ${burner.ticksLeft} more ticks.`);
else console.log(burner.item === null ? 'The burner is empty.' : `The burner holds ${burner.item.count} × ${burner.item.name}.`);
```

## setBurnerMode {#setBurnerMode}

```ts
import turtle from 'turtle';

turtle.select(0);   // a charged battery
turtle.fillBurner(1);
turtle.setBurnerMode('discharge');   // charges the turtle from it, tick by tick
```

## compareTo {#compareTo}

```ts
import turtle from 'turtle';

turtle.select(0);
for (let slot = 1; slot < turtle.getInventorySize(); slot++) {
    if (turtle.compareTo(slot)) turtle.transferTo(slot);   // stack equal items together
}
```

## transferTo {#transferTo}

```ts
import turtle from 'turtle';

turtle.select(0);
turtle.transferTo(turtle.getInventorySize() - 1, 8);   // move 8 items to the last slot
```

## getInventorySize {#getInventorySize}

```ts
import turtle from 'turtle';

let free = 0;
for (let slot = 0; slot < turtle.getInventorySize(); slot++) if (turtle.getItemCount(slot) === 0) free++;
console.log(`${free} of ${turtle.getInventorySize()} slots are free`);
```

## getSelectedSlot {#getSelectedSlot}

```ts
import turtle from 'turtle';

const before = turtle.getSelectedSlot();
turtle.select(3);
turtle.drop();
turtle.select(before);
```

## getEnergyCapacity {#getEnergyCapacity}

```ts
import turtle from 'turtle';

console.log(`${Math.round((100 * turtle.getEnergy()) / turtle.getEnergyCapacity())} % full`);
```

## getEnergyPerMovement {#getEnergyPerMovement}

```ts
import turtle from 'turtle';

const movesLeft = Math.floor(turtle.getEnergy() / turtle.getEnergyPerMovement());
console.log(movesLeft);
```

## setChargeRate {#setChargeRate}

```ts
import turtle from 'turtle';

turtle.setChargeRate('back', 2000);   // accept 2000 FE/t from a cable behind
```

## getChargeRate {#getChargeRate}

```ts
import turtle from 'turtle';

console.log(turtle.getChargeRate('back'));
```

## setDischargeRate {#setDischargeRate}

```ts
import turtle from 'turtle';

turtle.setDischargeRate('bottom', 500);   // let the machine below draw 500 FE/t
```

## getDischargeRate {#getDischargeRate}

```ts
import turtle from 'turtle';

console.log(turtle.getDischargeRate('bottom'));
```

## getMaxChargeRate {#getMaxChargeRate}

```ts
import turtle from 'turtle';

turtle.setChargeRate('back', turtle.getMaxChargeRate());   // as fast as the server allows
```

## getMaxDischargeRate {#getMaxDischargeRate}

```ts
import turtle from 'turtle';

console.log(`at most ${turtle.getMaxDischargeRate()} FE/t out`);
```

## transferEnergy {#transferEnergy}

```ts
import turtle from 'turtle';

const sent = turtle.transferEnergy('front', 10_000);   // once, as much as fits
console.log(sent);
```

## absorbEnergy {#absorbEnergy}

```ts
import turtle from 'turtle';

const got = turtle.absorbEnergy('back', 10_000);
console.log(`got ${got} FE`);
```

## equipModule {#equipModule}

```ts
import peripheral from 'peripheral';
import turtle from 'turtle';

turtle.select(1);   // a wireless modem
const name = turtle.equipModule();
const modem = peripheral.wrap(name);   // the module's device, on no side
console.log(`plugged in ${name}: ${modem?.types.join(', ')}`);
```

## unequipModule {#unequipModule}

```ts
import turtle from 'turtle';

turtle.select(2);   // an empty slot for it
if (!turtle.unequipModule(0)) console.log('module slot 0 is empty');
```

## getModules {#getModules}

```ts
import turtle from 'turtle';

for (const module of turtle.getModules()) {
    console.log(`${module.slot}: ${module.item.displayName} (${module.name ?? 'no device'})`);
}
```

## equip {#equip}

```ts
import turtle from 'turtle';

turtle.equip('left', 0);                     // a pickaxe from slot 0 into the left hand
const torch = turtle.equip('right', 1);      // torches into the right hand
console.log(`holding ${torch?.count ?? 0} torches`);
```

## unequip {#unequip}

```ts
import turtle from 'turtle';

turtle.select(turtle.getInventorySize() - 1);
if (turtle.unequip('right')) console.log('the right hand is empty now');
```

## getHand {#getHand}

```ts
import turtle from 'turtle';

const tool = turtle.getHand('left');
if (tool?.damage !== undefined && tool.maxDamage !== undefined && tool.damage > tool.maxDamage - 10) {
    console.log(`the ${tool.displayName} is nearly worn out`);
}
```

## hasHands {#hasHands}

```ts
import turtle from 'turtle';

if (!turtle.hasHands()) console.error('this turtle needs the mechanical hand upgrade');
```

## hasCrafting {#hasCrafting}

```ts
import turtle from 'turtle';

if (!turtle.hasCrafting()) console.error('this turtle needs the crafting upgrade');
```

## getGrid {#getGrid}

```ts
import turtle from 'turtle';

for (const [slot, item] of turtle.getGrid() ?? []) console.log(`${slot}: ${item.count} × ${item.name}`);
```

## toGrid {#toGrid}

```ts
import turtle from 'turtle';

// Planks from the selected slot: one into the middle and one below it.
turtle.toGrid(4, 1);
turtle.toGrid(7, 1);
```

## fromGrid {#fromGrid}

```ts
import turtle from 'turtle';

const moved = turtle.fromGrid(4);
console.log(`${moved} items back from the middle`);
```

## clearGrid {#clearGrid}

```ts
import turtle from 'turtle';

console.log(`${turtle.clearGrid()} items back in the inventory`);
```

## craft {#craft}

```ts
import turtle from 'turtle';

turtle.toGrid(4, 1);
turtle.toGrid(7, 1);
turtle.craft();
```

## isMiningTool {#isMiningTool}

```ts
import turtle from 'turtle';

const side = turtle.isMiningTool('left') ? 'left' : 'right';
for (let slot = 0; slot < turtle.getInventorySize(); slot++) if (turtle.isMiningTool(slot)) console.log(`a spare pickaxe in slot ${slot}`);
turtle.dig(side);
```

## isTool {#isTool}

```ts
import turtle from 'turtle';

if (!turtle.isTool('left') && !turtle.isTool('right')) console.error('put a tool into a hand first');
```

## inspect {#inspect}

```ts
import turtle from 'turtle';

const block = turtle.inspect();
if (block?.tags?.has('minecraft:logs')) turtle.dig();
```

## inspectUp {#inspectUp}

```ts
import turtle from 'turtle';

console.log(turtle.inspectUp()?.name ?? 'air');
```

## inspectDown {#inspectDown}

```ts
import turtle from 'turtle';

const below = turtle.inspectDown();
if (below?.name === 'minecraft:wheat' && below.state.age === 7) turtle.digDown();   // ripe
```

## inspectEntity {#inspectEntity}

```ts
import turtle from 'turtle';

if (turtle.inspectEntity()?.name === 'minecraft:sheep') turtle.attack();   // shears shear it
```

## inspectEntityUp {#inspectEntityUp}

```ts
import turtle from 'turtle';

console.log(turtle.inspectEntityUp()?.name ?? 'nothing above');
```

## inspectEntityDown {#inspectEntityDown}

```ts
import turtle from 'turtle';

const below = turtle.inspectEntityDown();
if (below?.health !== undefined && below.health !== null) console.log(`${below.name}: ${below.health} health`);
```

## getItemDetail {#getItemDetail}

```ts
import turtle from 'turtle';

const item = turtle.getItemDetail(0);
if (item) console.log(`${item.count} × ${item.name}`);
const detailed = turtle.getItemDetail(0, true);   // also components and the tooltip
console.log(detailed?.displayName);
```

