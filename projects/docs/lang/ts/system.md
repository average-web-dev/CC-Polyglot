<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# system

## gameDate {#gameDate}

```ts
import system from 'system';

const now = system.gameDate();
console.log(now.toISOString().slice(11, 16));   // "18:30"
console.log(`day ${system.day()}, ${now.getUTCHours()}:${String(now.getUTCMinutes()).padStart(2, '0')}`);
```

## on {#on}

```ts
import system from 'system';

system.on('redstone', () => console.log('A redstone input changed.'));
system.on('processEnd', (info, code) => console.log(`Process ${info.pid} ended with ${code}.`));
```
