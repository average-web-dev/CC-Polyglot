<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# modem

## open {#open}

```ts
import peripheral from 'peripheral';
import system from 'system';

const [modem] = peripheral.find('modem');
modem.open(42);
system.on('modem_message', (side, channel, replyChannel, message) => {
    if (channel === 42) console.log(message);
});
```

## isOpen {#isOpen}

```ts
import peripheral from 'peripheral';

const [modem] = peripheral.find('modem');
if (!modem.isOpen(42)) modem.open(42);
```

## close {#close}

```ts
import peripheral from 'peripheral';

const [modem] = peripheral.find('modem');
modem.close(42);
```

## closeAll {#closeAll}

```ts
import peripheral from 'peripheral';

for (const modem of peripheral.find('modem')) modem.closeAll();
```

## transmit {#transmit}

```ts
import peripheral from 'peripheral';

const [modem] = peripheral.find('modem');
modem.transmit(42, 43, { type: 'status', fuel: 812 });   // answers come back on 43
```

## isWireless {#isWireless}

```ts
import peripheral from 'peripheral';

const [modem] = peripheral.find('modem', (device) => device.isWireless());
console.log(modem ? `Wireless modem: ${modem.id}` : 'No wireless modem.');
```
