<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# monitor

## setTextScale {#setTextScale}

```ts
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
monitor.setTextScale(2);   // from 0.5 to 5, in steps of 0.5
```

## getTextScale {#getTextScale}

```ts
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
console.log(monitor.getTextScale());
```

## getTty {#getTty}

```ts
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
const tty = monitor.getTty();
const { columns, rows } = tty.getSize();
console.log(`The monitor shows ${columns} × ${rows} characters.`);
```
