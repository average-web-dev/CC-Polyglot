<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# player

## size {#size}

```ts
import player from 'player';

console.log(`${player.size()} slots`);   // 41: hotbar, the rest, armour, offhand
```

## list {#list}

```ts
import player from 'player';

for (const [slot, item] of player.list()) console.log(`${slot}: ${item.count} x ${item.name}`);
```

## getItemDetail {#getItemDetail}

```ts
import player from 'player';

const tool = player.getItemDetail(player.getHands().main);
if (tool?.durability !== undefined && tool.durability < 0.1) console.log('Your tool is nearly broken');
```

## getHands {#getHands}

```ts
import player from 'player';

const { main, off, pocket } = player.getHands();
console.log(`main hand: slot ${main}, offhand: slot ${off}, this pocket computer: slot ${pocket}`);
```

## inspect {#inspect}

```ts
import player from 'player';

const target = player.inspect();
if (target?.kind === 'block') console.log(`${target.block!.name}, ${target.face} side, ${target.distance.toFixed(1)} away`);
else if (target?.kind === 'entity') console.log(`a ${target.entity!.name}`);
```

## getState {#getState}

```ts
import player from 'player';

const { health, maxHealth, food, onFire } = player.getState();   // needs the player upgrade
console.log(`health ${health}/${maxHealth}, food ${food}${onFire ? ', burning!' : ''}`);
```

## chargeItem {#chargeItem}

```ts
import player from 'player';

console.log(`${player.chargeItem(40)} FE into the offhand`);   // needs the charger upgrade
```

## dischargeItem {#dischargeItem}

```ts
import player from 'player';

console.log(`${player.dischargeItem(0, 1000)} FE from the first hotbar slot`);
```

## setAutoCharge {#setAutoCharge}

```ts
import player from 'player';

player.setAutoCharge(true);   // whatever the player holds is charged every tick
```

## isAutoCharge {#isAutoCharge}

```ts
import player from 'player';

console.log(player.isAutoCharge() ? 'charging the hands' : 'not charging');
```

## listContainer {#listContainer}

```ts
import player from 'player';

// The contents of the shulker box in slot 9.
for (const [slot, item] of player.listContainer(9) ?? []) console.log(`${slot}: ${item.count} x ${item.name}`);
```

## getContainerItemDetail {#getContainerItemDetail}

```ts
import player from 'player';

console.log(player.getContainerItemDetail(9, 0)?.displayName ?? 'empty');
```

## moveItem {#moveItem}

```ts
import player from 'player';

// Put the item of slot 9 into the hotbar's first slot.
player.moveItem(9, 0);
```

## swapItems {#swapItems}

```ts
import player from 'player';

// Burning: put on the fire protection chestplate from slot 20 (38 is the chest slot).
if (player.getState().onFire) player.swapItems(20, 38);
```

## dropItem {#dropItem}

```ts
import player from 'player';

const dropped = player.dropItem(35, 16);
console.log(`threw ${dropped} items`);
```

## pushToContainer {#pushToContainer}

```ts
import player from 'player';

// Put the cobblestone of slot 1 into the backpack in slot 9.
player.pushToContainer(9, 1);
```

## pullFromContainer {#pullFromContainer}

```ts
import player from 'player';

// Take 16 items out of the backpack's first slot into the hotbar's second slot.
player.pullFromContainer(9, 0, 16, 1);
```

## getGrid {#getGrid}

```ts
import player from 'player';

const grid = player.getGrid();
if (grid === null) console.log('No crafting upgrade');
else for (const [slot, item] of grid) console.log(`${slot}: ${item.count} x ${item.name}`);
```

## toGrid {#toGrid}

```ts
import player from 'player';

// Two planks from slot 9 above each other: sticks.
player.toGrid(9, 1, 1);
player.toGrid(9, 4, 1);
player.craft();
```

## fromGrid {#fromGrid}

```ts
import player from 'player';

// Take the middle of the grid back into the hotbar's first slot.
player.fromGrid(4, undefined, 0);
```

## clearGrid {#clearGrid}

```ts
import player from 'player';

console.log(`${player.clearGrid()} items back in the inventory`);
```

## craft {#craft}

```ts
import player from 'player';

// A log in the grid: planks, as many as the logs give.
player.toGrid(9, 0);
player.craft();
```

## use {#use}

```ts
import player from 'player';

// Shear the sheep the player looks at with the shears in slot 5.
if (player.inspect()?.entity?.name === 'minecraft:sheep') player.use(5);
// Place a block from slot 2 against the block looked at, sneaking so a chest is not opened.
player.use(2, { sneak: true });
```
