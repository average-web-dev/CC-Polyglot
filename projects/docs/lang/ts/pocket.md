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

## getFacing {#getFacing}

```ts
import pocket from 'pocket';

const { yaw, pitch } = pocket.getFacing();   // needs a compass or a wireless modem
const sides = ['south', 'west', 'north', 'east'];
console.log(`facing ${sides[Math.round((((yaw % 360) + 360) % 360) / 90) % 4]}, looking ${pitch < 0 ? 'up' : 'down'}`);
```
