<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# devices/pocket_equipment

## size {#size}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(`the box has ${box.size!()} slots`);
```

## list {#list}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
for (const [slot, item] of box.list!()) console.log(`${slot}: ${item.count} × ${item.name}`);
```

## getItemDetail {#getItemDetail}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(box.getItemDetail!(0)?.displayName);
```

## getItemLimit {#getItemLimit}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
console.log(box.getItemLimit!(0));   // 64
```

## moveItems {#moveItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
box.moveItems!(0, undefined, 26);   // the first slot of the box into its last slot
```

## pushItems {#pushItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
const [chest] = peripheral.find('inventory');
box.pushItems!(chest.id, 0);   // slot 0 of the box into the chest
```

## pullItems {#pullItems}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
const [chest] = peripheral.find('inventory');
box.pullItems!(chest.id, 0, 64);
```

## openInventory {#openInventory}

```ts
import peripheral from 'peripheral';

const [box] = peripheral.find('pocket_equipment', (d) => d.types.includes('inventory'));   // an equipped shulker box
box.openInventory!();   // the player holding the pocket computer sees the box's contents
```

## tanks {#tanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const lava = tank.tanks!().get(0);
console.log(lava ? `${lava.amount} mB of ${lava.name}` : 'empty');
```

## pump {#pump}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const pumped = tank.pump!();   // the water source the player looks at, as an empty bucket would
console.log(`${pumped} mB`);
```

## pour {#pour}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
tank.pour!(1000, 'minecraft:water');   // where the player looks, as a water bucket would
```

## getTanks {#getTanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [info] = tank.getTanks!();
console.log(`${info.amount} / ${info.capacity} mB`);
```

## getCapacity {#getCapacity}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getCapacity!());   // 8000
```

## getFluidLimits {#getFluidLimits}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
console.log(tank.getFluidLimits!('minecraft:water').canInsert);
```

## pushFluid {#pushFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [machine] = peripheral.find('fluid_storage');
tank.pushFluid!(machine.id, 1000);
```

## pullFluid {#pullFluid}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('pocket_equipment', (d) => d.types.includes('fluid_storage'));   // an equipped tank
const [source] = peripheral.find('fluid_storage');
tank.pullFluid!(source.id);
```

## getEnergy {#getEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('pocket_equipment', (d) => d.types.includes('energy_storage'));
console.log(`${battery.getEnergy!()} FE in the battery`);
```

## getEnergyCapacity {#getEnergyCapacity}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('pocket_equipment', (d) => d.types.includes('energy_storage'));
console.log(battery.getEnergyCapacity!());
```

## getEnergyLimits {#getEnergyLimits}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('pocket_equipment', (d) => d.types.includes('energy_storage'));
console.log(battery.getEnergyLimits!().maxExtract);
```

## pushEnergy {#pushEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('pocket_equipment', (d) => d.types.includes('energy_storage'));
const [machine] = peripheral.find('energy_storage');
battery.pushEnergy!(machine.id, 10_000);
```

## pullEnergy {#pullEnergy}

```ts
import peripheral from 'peripheral';

const [battery] = peripheral.find('pocket_equipment', (d) => d.types.includes('energy_storage'));
const [cell] = peripheral.find('energy_storage');
battery.pullEnergy!(cell.id);
```
