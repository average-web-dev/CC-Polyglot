<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# peripheral

## Introduction {#_intro}

```ts
import peripheral from 'peripheral';

let [cell] = peripheral.find('energy_storage');
let [machine] = peripheral.find('energy_storage', (device) => device !== cell);
cell.pushEnergy(machine.id, 1000);
```

```ts
import peripheral from 'peripheral';

let [box] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));
for (let slot = 0; slot < 16; slot++) box?.pullItemsFromTurtle?.(slot);
```

```ts
import peripheral from 'peripheral';

let [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage'));
if (tank && tank.pumpDown!() > 0) console.log(tank.tanks!().get(1));
```


## list {#list}

```ts
import peripheral from 'peripheral';

for (const device of peripheral.list()) console.log(`${device.id}: ${device.types.join(', ')}`);
```

## get {#get}

```ts
import peripheral from 'peripheral';

const info = peripheral.get('/dev/left');   // an id or a path under /dev
console.log(info ? info.types : 'nothing on the left');
```

## wrap {#wrap}

```ts
import peripheral from 'peripheral';

const monitor = peripheral.wrap('monitor_0');
monitor?.setTextScale(0.5);
```

## find {#find}

```ts
import peripheral from 'peripheral';

const chests = peripheral.find('inventory', (device) => device.size() >= 54);   // double chests only
console.log(`${chests.length} big chests`);
```

## on {#on}

```ts
import peripheral from 'peripheral';

peripheral.on('attach', (device) => console.log(`attached: ${device.id} (${device.types.join(', ')})`));
peripheral.on('detach', (device) => console.log(`removed: ${device.id}`));
```

## once {#once}

```ts
import peripheral from 'peripheral';

console.log('Place a disk drive next to the computer …');
peripheral.once('attach', (device) => console.log(`thanks: ${device.id}`));
```

## off {#off}

```ts
import peripheral from 'peripheral';

const log = (device: { id: string }) => console.log(device.id);
peripheral.on('attach', log);
setTimeout(() => peripheral.off('attach', log), 60_000);
```

## getNames {#getNames}

```ts
import peripheral from 'peripheral';

console.log(peripheral.getNames());   // ['left', 'monitor_0', …]
```

## getDeviceOn {#getDeviceOn}

```ts
import peripheral from 'peripheral';

const id = peripheral.getDeviceOn('top');   // the id of the device on that side
if (id !== null) console.log(peripheral.getType(id));
```

## getUuid {#getUuid}

```ts
import peripheral from 'peripheral';

const uuid = peripheral.getUuid('monitor_0');   // stays the same when the device is renamed
console.log(uuid);
```

## isPresent {#isPresent}

```ts
import peripheral from 'peripheral';

if (!peripheral.isPresent('back')) console.error('Attach a modem to the back.');
```

## getType {#getType}

```ts
import peripheral from 'peripheral';

console.log(peripheral.getType('left'));   // e.g. ['inventory'] for a chest
```

## hasType {#hasType}

```ts
import peripheral from 'peripheral';

if (peripheral.hasType('right', 'modem')) console.log('a modem on the right');
```

## getMethods {#getMethods}

```ts
import peripheral from 'peripheral';

console.log(peripheral.getMethods('left')?.join(', '));
```

## call {#call}

```ts
import peripheral from 'peripheral';

const size = peripheral.call('left', 'size') as number;   // as chest.size(), by name
console.log(size);
```
