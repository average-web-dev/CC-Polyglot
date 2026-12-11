<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# compass

## getTarget {#getTarget}

```ts
import peripheral from 'peripheral';

const [compass] = peripheral.find('compass');
const target = compass.getTarget();   // where the needle points: spawn, or a lodestone
if (target === null) console.log('The needle spins.');
else console.log(`Towards x ${target.x.toFixed(2)}, z ${target.z.toFixed(2)}`);
```
