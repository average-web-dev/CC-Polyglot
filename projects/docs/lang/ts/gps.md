<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# gps

## GPS_PORT {#GPS_PORT}

```ts
import dgram from 'dgram';
import { GPS_PORT } from 'gps';

const socket = dgram.createSocket('udp4');
socket.bind(GPS_PORT);   // what a GPS host listens on
```

## locate {#locate}

```ts
import gps from 'gps/promises';

const position = await gps.locate({ timeout: 2 });
if (position === null) console.error('No GPS fix: are four hosts in range?');
else console.log(`I am at ${position.floor()}`);
```
