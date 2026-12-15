<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

## equipModule {#equipModule}

```ts
import pocket from 'pocket';
import peripheral from 'peripheral';

// The first module in the player's inventory (a wireless modem, say) into the first free module slot.
const name = pocket.equipModule();
const modem = peripheral.wrap(name);
```

## unequipModule {#unequipModule}

```ts
import pocket from 'pocket';

if (pocket.unequipModule(1)) console.log('The module in slot 1 is back in your inventory.');
```

## getModules {#getModules}

```ts
import pocket from 'pocket';

for (const { slot, name, item } of pocket.getModules()) {
    console.log(`${slot}: ${item.displayName} (${name})`);
}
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
