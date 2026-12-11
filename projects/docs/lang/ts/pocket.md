<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

## equipBack {#equipBack}

```ts
import pocket from 'pocket';

// The wireless modem in the selected slot goes onto the pocket computer's back.
if (!pocket.equipBack()) console.error('Nothing in the selected slot can be equipped.');
```

## unequipBack {#unequipBack}

```ts
import pocket from 'pocket';

if (pocket.unequipBack()) console.log('The upgrade is back in your inventory.');
```

## getFacing {#getFacing}

```ts
import pocket from 'pocket';

const { yaw, pitch } = pocket.getFacing();   // needs a compass or a wireless modem
const sides = ['south', 'west', 'north', 'east'];
console.log(`facing ${sides[Math.round((((yaw % 360) + 360) % 360) / 90) % 4]}, looking ${pitch < 0 ? 'up' : 'down'}`);
```
