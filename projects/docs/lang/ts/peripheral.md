<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# peripheral

## Introduction {#_intro}

<!-- seed -->
```ts
import peripheral from 'peripheral';

let [cell] = peripheral.find('energy_storage');
let [machine] = peripheral.find('energy_storage', (device) => device !== cell);
cell.pushEnergy(machine.id, 1000);
```

```ts
import peripheral from 'peripheral';

let [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));
for (let slot = 1; slot <= 16; slot++) box?.pullItemsFromTurtle?.(slot);
```

```ts
import peripheral from 'peripheral';

let [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));
if (tank && tank.pumpDown!() > 0) console.log(tank.tanks!()[1]);
```
