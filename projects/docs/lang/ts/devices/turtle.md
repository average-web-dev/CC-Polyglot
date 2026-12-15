<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# devices/turtle

## getUpgrades {#getUpgrades}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const upgrades = other.getUpgrades();
for (const [slot, item] of upgrades.items) console.log(`${slot} of ${upgrades.size}: ${item.name}`);
```

## getModules {#getModules}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
for (const [slot, item] of other.getModules().items) console.log(`module ${slot}: ${item.name}`);
```

## getHands {#getHands}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const hands = other.getHands();
console.log(hands === null ? 'no hands' : `right: ${hands.right?.name ?? 'empty'}, left: ${hands.left?.name ?? 'empty'}`);
```

## getBurner {#getBurner}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
console.log(other.getBurner().item?.name ?? 'the burner is empty');
```

## getGrid {#getGrid}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const grid = other.getGrid();
if (grid === null) console.log('no crafting grid');
else for (const [slot, item] of grid.items) console.log(`grid slot ${slot}: ${item.name}`);
```

## pushUpgrade {#pushUpgrade}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
if (other.pushUpgrade(0, chest.id) === 0) console.log('no upgrade in slot 0, or the chest is full');
```

## pullUpgrade {#pullUpgrade}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pullUpgrade(chest.id, 0);   // the upgrade in the chest's first slot, into the first free upgrade slot
```

## pushModule {#pushModule}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pushModule(1, chest.id);   // the turtle's second module into the chest
```

## pullModule {#pullModule}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pullModule(chest.id, 3, 0);   // a modem from the chest's slot 3 into module slot 0
```

## pushHand {#pushHand}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pushHand('left', chest.id);   // the worn pickaxe into the chest
```

## pullHand {#pullHand}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pullHand(chest.id, 0, 'right', 32);   // 32 torches from the chest's slot 0 into the right hand
```

## pushGrid {#pushGrid}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pushGrid(4, chest.id);   // the middle of the grid into the chest
```

## pullGrid {#pullGrid}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pullGrid(chest.id, 0, 4, 1);   // one item from the chest's slot 0 into the middle of the grid
```

## pushBurner {#pushBurner}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
console.log(`took ${other.pushBurner(chest.id)} items out of the burner`);
```

## pullBurner {#pullBurner}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
const [chest] = peripheral.find('minecraft:chest');
other.pullBurner(chest.id, 0, 16);   // up to 16 coal from the chest's first slot
```

## turnOn {#turnOn}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
if (!other.isOn()) other.turnOn();
```

## shutdown {#shutdown}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
other.shutdown();
```

## reboot {#reboot}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
other.reboot();
```

## getID {#getID}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
console.log(`turtle #${other.getID()}`);
```

## isOn {#isOn}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
console.log(other.isOn() ? 'running' : 'off');
```

## getLabel {#getLabel}

```ts
import peripheral from 'peripheral';

const [other] = peripheral.find('turtle');
console.log(other.getLabel() ?? 'no label');
```
