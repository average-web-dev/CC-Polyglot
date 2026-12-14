<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# devices/turtle_equipment

## size {#size}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(`the box has ${box.size!()} slots`);
```

## list {#list}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
for (const [slot, item] of box.list!()) console.log(`${slot}: ${item.count} × ${item.name}`);
```

## getItemDetail {#getItemDetail}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(box.getItemDetail!(0)?.displayName);
```

## getItemLimit {#getItemLimit}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(box.getItemLimit!(0));   // 64
```

## moveItems {#moveItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
box.moveItems!(0, undefined, 26);   // the first slot of the box into its last slot
```

## pushItems {#pushItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
const [chest] = peripheral.find('inventory');
box.pushItems!(chest.id, 0);   // slot 0 of the box into the chest
```

## pullItems {#pullItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
const [chest] = peripheral.find('inventory');
box.pullItems!(chest.id, 0, 64);
```

## pushItemsToTurtle {#pushItemsToTurtle}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
box.pushItemsToTurtle!(0, 16, 15);   // 16 items from the box's slot 0 into the turtle's slot 15
```

## pullItemsFromTurtle {#pullItemsFromTurtle}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
for (let slot = 1; slot < 16; slot++) box.pullItemsFromTurtle!(slot);   // stash everything but slot 0
```

## tanks {#tanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const lava = tank.tanks!().get(0);
console.log(lava ? `${lava.amount} mB of ${lava.name}` : 'empty');
```

## getTanks {#getTanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [info] = tank.getTanks!();
console.log(`${info.amount} / ${info.capacity} mB`);
```

## getCapacity {#getCapacity}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getCapacity!());   // 8000
```

## getFluidLimits {#getFluidLimits}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getFluidLimits!('minecraft:water').canInsert);
```

## pushFluid {#pushFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [machine] = peripheral.find('fluid_storage');
tank.pushFluid!(machine.id, 1000);
```

## pullFluid {#pullFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [source] = peripheral.find('fluid_storage');
tank.pullFluid!(source.id);
```

## pump {#pump}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const pumped = tank.pump!();   // the lava source in front
console.log(`${pumped} mB`);
```

## pumpUp {#pumpUp}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.pumpUp!(250);
```

## pumpDown {#pumpDown}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
while (tank.pumpDown!() > 0) {}   // empty the cauldron below
```

## pour {#pour}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.pour!();   // a water source in front, as a bucket does
tank.pour!(1000, 'minecraft:lava');   // from a multi-tank: pick the fluid
```

## pourUp {#pourUp}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.pourUp!(1000);
```

## pourDown {#pourDown}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.pourDown!();   // put out the fire below
```

## fill {#fill}

```ts
import turtle from 'turtle';
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
turtle.select(0);   // an empty bucket
tank.fill!(0);   // now a lava bucket
```

## drain {#drain}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.drain!(1);   // the water bucket in slot 1 becomes empty
```

## burn {#burn}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(`lit ${tank.burn!(1000)} mB of lava`);
```

## feedBurner {#feedBurner}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.feedBurner!(true);   // keeps the turtle full from the tank's lava
```

## setFillRate {#setFillRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.setFillRate!('back', 100);   // a pipe behind may fill 100 mB/t
```

## getFillRate {#getFillRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getFillRate!('back'));
```

## setDrainRate {#setDrainRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.setDrainRate!('bottom', 50);   // a machine below may take 50 mB/t
```

## getDrainRate {#getDrainRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getDrainRate!('bottom'));   // 0 unless set
```

## getMaxFillRate {#getMaxFillRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.setFillRate!('back', tank.getMaxFillRate!());
```

## getMaxDrainRate {#getMaxDrainRate}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(`at most ${tank.getMaxDrainRate!()} mB/t`);
```

## transferFluid {#transferFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.transferFluid!('front', 500, 'minecraft:water');   // into the machine in front
```

## absorbFluid {#absorbFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.absorbFluid!('top', 1000);   // from the tank above
```

## getEnergy {#getEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
console.log(`${battery.getEnergy!()} FE in the battery`);
```

## getEnergyCapacity {#getEnergyCapacity}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
console.log(battery.getEnergyCapacity!());
```

## getEnergyLimits {#getEnergyLimits}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
console.log(battery.getEnergyLimits!().maxExtract);
```

## pushEnergy {#pushEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
const [machine] = peripheral.find('energy_storage');
battery.pushEnergy!(machine.id, 10_000);
```

## pullEnergy {#pullEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
const [cell] = peripheral.find('energy_storage');
battery.pullEnergy!(cell.id);
```

## pushEnergyToTurtle {#pushEnergyToTurtle}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
battery.pushEnergyToTurtle!();   // charge the turtle from the battery
```

## pullEnergyFromTurtle {#pullEnergyFromTurtle}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
battery.pullEnergyFromTurtle!(50_000);   // store spare energy in the battery
```

