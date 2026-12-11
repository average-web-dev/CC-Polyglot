<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# inventory

## size {#size}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory');
console.log(`${chest.list().size} of ${chest.size()} slots used`);
```

## list {#list}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory');
for (const [slot, item] of chest.list()) console.log(`slot ${slot}: ${item.count} × ${item.name}`);
```

## getItemDetail {#getItemDetail}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory');
const item = chest.getItemDetail(0);   // the first slot
if (item !== null) console.log(`${item.displayName}, ${item.count} of ${item.maxCount}`);
```

## getItemLimit {#getItemLimit}

```ts
import peripheral from 'peripheral';

const [barrel] = peripheral.find('inventory');
console.log(barrel.getItemLimit(0));   // 64 for a barrel
```

## moveItems {#moveItems}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory');
chest.moveItems(0);                         // the first slot onto stacks of the same item, then into empty slots
chest.moveItems(1, 16, chest.size() - 1);   // 16 items of the second slot into the last slot
```

## pushItems {#pushItems}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory', (device) => device.id.includes('chest'));
const [furnace] = peripheral.find('inventory', (device) => device.id.includes('furnace'));
for (const [slot, item] of chest.list()) {
    if (item.name === 'minecraft:raw_iron') chest.pushItems(furnace.id, slot, 64, 0);   // into the furnace's input slot
}
```

## pullItems {#pullItems}

```ts
import peripheral from 'peripheral';

const [chest] = peripheral.find('inventory', (device) => device.id.includes('chest'));
const [furnace] = peripheral.find('inventory', (device) => device.id.includes('furnace'));
chest.pullItems(furnace.id, 2);   // take the furnace's output (its third slot)
```
