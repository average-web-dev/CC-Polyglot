---
module: player
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# player

The player carrying the pocket computer: their items, what they look at, their state, and acting as them. The module
exists only on pocket computers, and only ever reaches the player carrying this one: never another player, and nothing
while the pocket computer lies on a lectern or on the ground (`ERR_POCKET_NO_PLAYER`).

Slots are the player's inventory: 0–8 the hotbar, 9–35 the rest, 36–39 the armour (feet, legs, chest, head) and 40 the
offhand (from 1 in Lua). The names follow an [`inventory`](./devices/inventory.md), so a program that knows a chest
knows the player.

What a program may do depends on the server and on the pocket computer:

- Reading the player's items, hands and what they look at works unless the server's `pocket.player_access` is `off`
  (`EPERM`).
- The player's state and the contents of item containers they carry need the **player upgrade** (an armour stand for
  now) in the pocket computer's upgrade slots (`ERR_NO_PLAYER_UPGRADE`).
- Charging the player's items from the pocket computer's batteries needs the **charger upgrade** (the pocket charger)
  in its upgrade slots (`ERR_NO_CHARGER`), and a battery among its modules (`ERR_NO_ENERGY`).
- Moving, dropping and using items also need `pocket.player_access` at `full` (`EPERM` under `read_only`).

With the **crafting upgrade** (a crafting table) in its upgrade slots, the pocket computer has a 3 × 3 crafting grid of
its own, as a crafting turtle has. The player fills it on the pocket computer's crafting page; a program reads it with
`getGrid()` (player upgrade) and fills and crafts with `toGrid`, `fromGrid`, `clearGrid` and `craft` (player upgrade and
full access; `ERR_POCKET_NO_CRAFTING` without the crafting upgrade). Grid slots count row by row, 0 to 8 (1 to 9 in Lua).

The running pocket computer itself is never moved, dropped or used (`EBUSY`). An armour slot takes one piece of its kind
(a helmet, a carved pumpkin, an elytra), and armour with Curse of Binding does not leave its slot (`ERR_PLAYER_SLOT`).

What the player looks at is the pocket computer's target: the block or entity under their crosshair, within their
reach, as they see it (other players are looked through). `inspect()` describes it, `use()` acts on it, and an equipped
tank module ([`pocket_module`](./devices/pocket_module.md)) pumps and pours there. The target has no coordinates, only
the side of the block, the distance from the player's eyes and the way there (`vector`).

### Events

With the player upgrade, and unless `pocket.player_access` is `off`, the pocket computer hears what its player does.
Every pocket computer the player carries with the upgrade gets them, wherever it is in the inventory:

| Event | When | Gives |
|---|---|---|
| [`player_use`](./events-native.md#player_use) | a right click: a block, an entity, or the air with the item | the hand, its slot, the item, sneaking, the target (`null` for the air) |
| [`player_attack`](./events-native.md#player_attack) | a left click: starting to dig a block, attacking an entity, or the air | the main hand's slot, the item, sneaking, the target (`null` for the air) |
| [`player_inventory`](./events-native.md#player_inventory) | items changed, at most once per tick | the slots that changed |
| [`player_damage`](./events-native.md#player_damage) | the player took damage | the amount, the damage type, the attacker's type, the health left |
| [`player_burning`](./events-native.md#player_burning) | the player started or stopped burning | whether they burn |
| [`player_effect`](./events-native.md#player_effect) | an effect was added, removed or changed | the effect, the change, its level and time |

A click gives one event, even when the game goes on to use the item after a block did nothing with it. What a program
does itself with `use()` gives none. The item is only named: read its durability with `getItemDetail(slot)`.

```ts
import system from 'system';

system.on('player_damage', (amount, source) => {
    if (source === 'minecraft:on_fire' || source === 'minecraft:in_fire') console.log(`Burning: ${amount} damage`);
});
```

## size {#size}

The number of slots of the player's inventory: 41.

## list {#list}

The player's items by slot, only the slots that hold something, with the basic [item details](../reference/item-details.md)
(`name`, `count`, `nbt`).

## getItemDetail {#getItemDetail}

The full [item details](../reference/item-details.md) of the item in a slot (durability, energy, what it holds, its
components), nothing for an empty slot.

## getHands {#getHands}

Which slots the player's hands are, and where the pocket computer is.

## inspect {#inspect}

What the player looks at: `kind` `block` with the side looked at (`face`) and its
[block details](../reference/block-details.md), or `entity` with the entity's details (as
[`commands.getEntities`](./commands.md#getEntities) gives them), and the `distance` from the player's eyes; nothing
when nothing is in reach. Works from anywhere in the player's inventory.

## getState {#getState}

The player's health, hunger, air, fire, effects and experience level. Needs the player upgrade.

## chargeItem {#chargeItem}

Moves energy from the pocket computer's batteries into an item of the player, at most `limit`. Gives the energy moved:
0 when nothing moved (an empty slot, an item that holds no energy or is full, empty batteries, the pocket computer
itself). Needs the charger upgrade.

## dischargeItem {#dischargeItem}

Moves energy from an item of the player into the pocket computer's batteries, at most `limit`. Gives the energy moved,
0 when nothing moved. Needs the charger upgrade.

## setAutoCharge {#setAutoCharge}

Charges the items in the player's hands every tick, as much as they and the batteries allow. Off until switched on
(which needs the charger upgrade), and off again when the charger is removed or the computer restarts.

## isAutoCharge {#isAutoCharge}

Whether the items in the player's hands are charged every tick.

## listContainer {#listContainer}

The items inside an item that holds items in one of the player's slots (a shulker box, another mod's backpack), as
`list` gives the player's; nothing when the item there holds no items. Needs the player upgrade.

## getContainerItemDetail {#getContainerItemDetail}

The full details of an item inside an item container in one of the player's slots, nothing for an empty slot of it.
Needs the player upgrade; fails with `ERR_PLAYER_CANNOT_USE` when the item holds no items.

## moveItem {#moveItem}

Moves items from one of the player's slots to another, at most `limit`: into an empty slot or onto the same item. Gives
the number moved, 0 when the slot is empty or the other holds another item or is full. Needs the player upgrade and full
access.

## swapItems {#swapItems}

Swaps the items of two of the player's slots, as a player swaps armour or a tool. False when both are empty. Needs the
player upgrade and full access.

## dropItem {#dropItem}

Throws items from one of the player's slots, at most `count` (the whole stack if left out), as the player throws them.
Gives the number dropped. Needs the player upgrade and full access.

## pushToContainer {#pushToContainer}

Moves items from one of the player's slots into an item container in another slot, at most `limit`, into the
container's slot `inner` or wherever it takes them. Gives the number moved. Needs the player upgrade and full access.

## pullFromContainer {#pullFromContainer}

Moves items out of slot `inner` of an item container in one of the player's slots, at most `limit`, into the player's
slot `to` or into the hotbar and the rest of the inventory. Gives the number moved. Needs the player upgrade and full
access.

## getGrid {#getGrid}

What the crafting grid holds, by grid slot (only the slots that hold something), with the basic
[item details](../reference/item-details.md); nothing without the crafting upgrade. Needs the player upgrade.

## toGrid {#toGrid}

Moves items from one of the player's slots into a slot of the crafting grid, at most `count`, where they stack with the
same item. Gives the number moved, 0 when the slot is empty or the grid slot holds another item or is full. Needs the
player upgrade and full access.

## fromGrid {#fromGrid}

Moves items from a slot of the crafting grid into the player's inventory, at most `count`: into the player's slot
`slot`, or where a picked up item goes. Gives the number moved. Needs the player upgrade and full access.

## clearGrid {#clearGrid}

Moves everything in the crafting grid into the player's inventory; what does not fit stays in the grid. Gives the
number moved. Needs the player upgrade and full access.

## craft {#craft}

Crafts with the items in the grid as a crafting table does, at most `count` times (64 if left out; 0 only checks that a
recipe matches). Each craft uses one item of every filled grid slot; what a recipe leaves (an empty bucket) stays in the
grid. The results go into the player's inventory, and are dropped at their feet when it is full. Fails with
`ERR_POCKET_NO_RECIPE` when no recipe matches. Needs the player upgrade and full access.

## use {#use}

Uses an item as the player themself on what they look at: shears on a sheep, a bucket on a cow, a block placed, a
button pressed. The pocket computer must be in one of the player's hands (`ERR_POCKET_NOT_HELD`); the item is the one in
their other hand, or the item of `slot`, which goes into that hand for the use and comes back after it, as what became
of it (the empty shears worn, a bucket of milk elsewhere in the inventory). With nothing in reach the item is used on
its own (an ender pearl). Items used over time (food, potions, a bow, a shield, a spyglass) are refused
(`ERR_PLAYER_CANNOT_USE`), and a block the player may not change gives `ERR_POCKET_PROTECTED`. Options: `sneak`. False
when the item did nothing there. Needs the player upgrade and full access.

## PlayerHands {#PlayerHands}

The slots of a player's hands.

- `main` (number): the main hand, the selected hotbar slot.
- `off` (number): the offhand, always 40 (41 in Lua).
- `pocket` (number): the slot the pocket computer is in.

## PlayerTarget {#PlayerTarget}

What the player looks at.

- `kind` (string): `block` or `entity`.
- `distance` (number): how far the point looked at is from the player's eyes, in blocks.
- `vector` ([LookVector](#LookVector)): from the player's eyes to the point looked at; its length is `distance`.
- `face` (string, optional): the side of the block looked at (`north`, `up`, …); only for a block.
- `block` (object, optional): the block's [details](../reference/block-details.md); only for a block.
- `entity` (object, optional): the entity's details; only for an entity.

## LookVector {#LookVector}

A way from the player's eyes, in blocks.

- `x` (number): the blocks to the east (west when negative).
- `y` (number): the blocks up (down when negative).
- `z` (number): the blocks to the south (north when negative).

## PlayerState {#PlayerState}

A player's state.

- `health` (number): the health, in half hearts.
- `maxHealth` (number): the most health.
- `absorption` (number): the extra health from absorption.
- `armor` (number): the armour points.
- `food` (number): the food level, 0 to 20.
- `saturation` (number): the saturation.
- `air` (number): the air left under water, in ticks.
- `maxAir` (number): the most air.
- `onFire` (boolean): whether the player burns.
- `fireTicks` (number): for how many more ticks they burn, 0 if they do not.
- `frozen` (boolean): whether they are fully frozen (powder snow).
- `effects` (array): the active effects.
- `experienceLevel` (number): the experience level.

## PlayerEffect {#PlayerEffect}

An effect on a player.

- `name` (string): the effect's id (`minecraft:fire_resistance`).
- `amplifier` (number): 0 for level I.
- `duration` (number): the ticks left, -1 for an infinite effect.
- `ambient` (boolean): whether it comes from a beacon or a conduit.

## PlayerUseOptions {#PlayerUseOptions}

How `use` acts.

- `sneak` (boolean, optional): the player sneaks while using the item, so a block is not opened but the item used on
  it. False if left out.
