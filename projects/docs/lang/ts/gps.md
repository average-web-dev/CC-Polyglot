<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# gps

## CHANNEL_GPS {#CHANNEL_GPS}

```ts
import peripheral from 'peripheral';
import { CHANNEL_GPS } from 'gps';

// Ask the hosts in range by hand, as CC's gps does: they answer on the reply channel.
const [modem] = peripheral.find('modem');
modem.open(CHANNEL_GPS);
modem.transmit(CHANNEL_GPS, CHANNEL_GPS, 'PING');
```

## locate {#locate}

```ts
import gps from 'gps/promises';

const position = await gps.locate({ timeout: 2 });
if (position === null) console.error('No GPS fix: are four hosts in range?');
else console.log(`I am at ${position.floor()}`);
```
