<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# energy_storage

## getEnergy {#getEnergy}

```ts
import peripheral from 'peripheral';

const [cell] = peripheral.find('energy_storage');
console.log(`${cell.getEnergy()} / ${cell.getEnergyCapacity()} FE`);
```

## getEnergyCapacity {#getEnergyCapacity}

```ts
import peripheral from 'peripheral';

const [cell] = peripheral.find('energy_storage');
const percent = Math.round((100 * cell.getEnergy()) / cell.getEnergyCapacity());
console.log(`${percent} % charged`);
```

## getEnergyLimits {#getEnergyLimits}

```ts
import peripheral from 'peripheral';

const [cell] = peripheral.find('energy_storage');
const limits = cell.getEnergyLimits();
if (!limits.canExtract) console.log('This block only takes energy.');
```

## pushEnergy {#pushEnergy}

```ts
import peripheral from 'peripheral';

const [battery, machine] = peripheral.find('energy_storage');
const moved = battery.pushEnergy(machine.id, 5000);
console.log(`Moved ${moved} FE`);
```

## pullEnergy {#pullEnergy}

```ts
import peripheral from 'peripheral';

const [battery, generator] = peripheral.find('energy_storage');
battery.pullEnergy(generator.id);   // as much as fits
```
