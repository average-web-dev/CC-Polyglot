<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

## equip {#equip}

```ts
import pocket from 'pocket';

// The wireless modem in the selected slot goes into the pocket computer's top slot, a battery into the bottom one.
pocket.equip();
pocket.equip('bottom');
```

## unequip {#unequip}

```ts
import pocket from 'pocket';

if (pocket.unequip('bottom')) console.log('The bottom upgrade is back in your inventory.');
```

## getEnergy {#getEnergy}

```ts
import pocket from 'pocket';

console.log(`energy ${pocket.getEnergy()} / ${pocket.getEnergyCapacity()} FE`);
```

## getEnergyCapacity {#getEnergyCapacity}

```ts
import pocket from 'pocket';

const capacity = pocket.getEnergyCapacity();
if (capacity === 0) console.log('no battery equipped');
```

## getFacing {#getFacing}

```ts
import pocket from 'pocket';

const { yaw, pitch } = pocket.getFacing();   // needs a compass or a wireless modem
const sides = ['south', 'west', 'north', 'east'];
console.log(`facing ${sides[Math.round((((yaw % 360) + 360) % 360) / 90) % 4]}, looking ${pitch < 0 ? 'up' : 'down'}`);
```

## inspect {#inspect}

```ts
import pocket from 'pocket';

const target = pocket.inspect();
if (target?.kind === 'block') console.log(`${target.block!.name}, ${target.face} side, ${target.distance.toFixed(1)} away`);
else if (target?.kind === 'entity') console.log(`a ${target.entity!.name}`);
```

## registerAction {#registerAction}

```ts
import pocket from 'pocket';
import system from 'system';

pocket.registerAction(1, 'Toggle the lights');
system.on('pocket_action', (action) => {
    if (action === 1) console.log('Lights!');
});
```

## unregisterAction {#unregisterAction}

```ts
import pocket from 'pocket';

pocket.registerAction(2, 'Take a note');
// … later, when the program no longer needs the key:
pocket.unregisterAction(2);
```

## getActions {#getActions}

```ts
import pocket from 'pocket';

for (const { action, label, pid, active } of pocket.getActions()) {
    console.log(`${action}: ${label} (process ${pid}${active ? '' : ', waiting'})`);
}
```
