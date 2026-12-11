<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fluid_storage

## tanks {#tanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('fluid_storage');
for (const [index, fluid] of tank.tanks()) console.log(`tank ${index}: ${fluid.amount} mB of ${fluid.name}`);
```

## getTanks {#getTanks}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('fluid_storage');
for (const info of tank.getTanks()) console.log(`${info.name ?? 'empty'}: ${info.amount} / ${info.capacity} mB`);
```

## getCapacity {#getCapacity}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('fluid_storage');
console.log(`${tank.getCapacity()} mB in all`);
```

## getFluidLimits {#getFluidLimits}

```ts
import peripheral from 'peripheral';

const [tank] = peripheral.find('fluid_storage');
const limits = tank.getFluidLimits('minecraft:lava');
if (limits.canInsert) console.log(`takes up to ${limits.maxInsert} mB of lava at once`);
```

## pushFluid {#pushFluid}

```ts
import peripheral from 'peripheral';

const [source, boiler] = peripheral.find('fluid_storage');
source.pushFluid(boiler.id, 1000, 'minecraft:water');
```

## pullFluid {#pullFluid}

```ts
import peripheral from 'peripheral';

const [tank, pump] = peripheral.find('fluid_storage');
const moved = tank.pullFluid(pump.id);
console.log(`${moved} mB pulled`);
```
