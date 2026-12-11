<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# computer

## turnOn {#turnOn}

```ts
import peripheral from 'peripheral';

for (const computer of peripheral.find('computer')) if (!computer.isOn()) computer.turnOn();
```

## shutdown {#shutdown}

```ts
import peripheral from 'peripheral';

const [neighbour] = peripheral.find('computer');
neighbour.shutdown();
```

## reboot {#reboot}

```ts
import peripheral from 'peripheral';

const [neighbour] = peripheral.find('computer');
neighbour.reboot();   // after copying a new program to it
```

## getID {#getID}

```ts
import peripheral from 'peripheral';

for (const computer of peripheral.find('computer')) console.log(`${computer.id}: computer #${computer.getID()}`);
```

## isOn {#isOn}

```ts
import peripheral from 'peripheral';

const [neighbour] = peripheral.find('computer');
console.log(neighbour.isOn() ? 'running' : 'off');
```

## getLabel {#getLabel}

```ts
import peripheral from 'peripheral';

const [neighbour] = peripheral.find('computer');
console.log(neighbour.getLabel() ?? '(no label)');
```
