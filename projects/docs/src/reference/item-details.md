---
title: Item details
---

<!--
SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Item details
Several functions in CC: Polyglot describe an item stack as a plain object: `turtle.getItemDetail()`,
`turtle.getEquippedLeft()` / `getEquippedRight()`, and the `list()` / `getItemDetail()` methods of every `inventory`
device (a chest, a barrel, another mod's storage, a shulker box equipped on a turtle). This page lists the fields those
objects may have. The TypeScript types are `ItemBasicDetail` and `ItemDetail`.

Some functions only return the [basic information](#basic-information): an inventory's `list()`, and
`turtle.getItemDetail()` without its `detailed` flag. The others return everything below. An empty slot is `null`.

```js
import turtle from 'turtle';
import peripheral from 'peripheral';

// The selected slot of a turtle: basic, then detailed.
let basic = turtle.getItemDetail();
let item = turtle.getItemDetail(3, true);

// A chest next to the computer, or behind a wired modem. Slots count from 1.
let [chest] = peripheral.find('inventory');
for (let [slot, stack] of Object.entries(chest.list())) {
    console.log(`${slot}: ${stack.count} × ${stack.name}`);
}
let first = chest.getItemDetail(1);
```

Other mods can add their own fields to the detailed information, so a program should not assume that a field it does
not know about is missing.

## Basic information
Item information will *always* contain:
 - `name: string`: The namespaced ID for this item, e.g. `minecraft:dirt`. See [the Minecraft wiki][item ids] for a
   list of vanilla item IDs.
 - `count: number`: The number of items in the stack.
 - `nbt?: string`: A hash of the item's [components](#components) that differ from a plain item of its kind; missing
   when there are none. While this does not expose any of them, it can be used to compare items: if two items have the
   same `name` and `nbt`, then all other properties (e.g. durability, enchantments) will be the same. (The name is
   kept from the time before item components.)

### Example
A stack of 32 Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
}
```

A turtle with an upgrade attached:

```js no-check
{
    name: "cc_polyglot:turtle_normal",
    count: 1,
    nbt: "a33095c2eb17c10e12f2b970c4e1b2bb",
}
```

## Display information
Common information shown in the item's tooltip:

 - `displayName: string`: The translated display name of the item. This uses the *server's* language. This will
   typically be English on multi-player servers, and your current language on single player.
 - `lore?: string[]`: Additional lore about this item, one string per line; missing when the item has none.

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    displayName: "Stripped Acacia Log",
}
```

## Max count
The maximum number of items this item can stack to:

 - `maxCount: number`: The max possible size of the item stack.

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    maxCount: 64,
}
```

## Item tags
The [tags][item tags] an item has.

 - `tags: { [tag: string]: boolean }`: The set of tags for this item. This is a mapping of tag name to `true`.

While the representation of tags is a little more complicated than a single list, this makes it very easy to check if an
item has a certain tag:

```js
import turtle from 'turtle';

/**
 * Whether the item in the given slot of the turtle is a log.
 * @param {number} slot
 */
function isLog(slot) {
    return turtle.getItemDetail(slot, true)?.tags['minecraft:logs'] === true;
}
```

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    tags: {
        "minecraft:acacia_logs": true,
        "minecraft:logs": true,
        "minecraft:logs_that_burn": true,
    },
}
```

## Item groups
The creative tabs this item appears on:

 - `itemGroups: { id?: string, displayName: string }[]`: The item groups this item appears on, each with its id and
   display name.

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    itemGroups: [
        {
            id: "minecraft:building_blocks",
            displayName: "Building Blocks",
        },
    ],
}
```

## Damage and durability
If this item can be damaged (e.g. a pickaxe), then its damage and durability will be available:
 - `damage?: number`: The amount of damage this item has taken.
 - `maxDamage?: number`: The maximum amount of damage this item can take.
 - `durability?: number`: If this item is damaged (i.e. the durability bar is visible), the percentage left on the
   durability bar, between 0 and 1 (inclusive).
 - `unbreakable?: boolean`: `true`, if the item is unbreakable.

### Example
An unused diamond pickaxe:

```js no-check
{
    name: "minecraft:diamond_pickaxe",
    count: 1,
    damage: 0,
    maxDamage: 1561,
}
```

A half-used wooden pickaxe:

```js no-check
{
    name: "minecraft:wooden_pickaxe",
    count: 1,
    damage: 21,
    maxDamage: 59,
    durability: 0.615,
}
```

## Energy
An item that holds energy (a battery, an energy tool; Forge Energy or Tech Reborn Energy) shows what it stores:
 - `energy?: { stored: number, capacity: number }`: The energy it stores, and how much it holds at most, in FE.

A turtle charges from such an item through `refuel`, which equips it for a moment.

## Enchantments
The enchantments this item has. This includes both tools and enchanted books.

 - `enchantments?: { name: string, level: number, displayName: string }[]`: The enchantments this item has; missing
   when it has none. Each enchantment has:
    - `name`: The namespaced ID for this enchantment, e.g. `minecraft:efficiency`. See [the Minecraft
      wiki][enchantment ids] for a list of vanilla enchantment IDs.
    - `level`: The level for this enchantment.
    - `displayName`: The translated display name for this enchantment.

### Example
A diamond pickaxe with Efficiency V:

```js no-check
{
    name: "minecraft:diamond_pickaxe",
    count: 1,
    enchantments: [
        {
            name: "minecraft:efficiency",
            level: 5,
            displayName: "Efficiency V",
        },
    ],
}
```

## Potion effects
The effects this potion (or potion-imbued item, such as a tipped arrow) has:

 - `potionEffects?: { name: string, displayName: string, potency?: number, duration?: number }[]`: The effects this
   item has; missing when it has none. Each potion effect has:
    - `name`: The namespaced ID for this effect, e.g. `minecraft:regeneration`. See [the Minecraft wiki][effect
      ids] for a list of vanilla effect IDs.
    - `displayName`: The translated display name for this potion effect.
    - `potency`: The potency of this effect (`2` for "Regeneration II"); missing for the first level.
    - `duration`: How long this effect lasts, in seconds (`Infinity` for an endless one); missing for an instant
      effect.

### Example
A basic Potion of Healing:

```js no-check
{
    name: "minecraft:potion",
    displayName: "Potion of Healing",
    potionEffects: [
        {
            name: "minecraft:instant_health",
            displayName: "Instant Health",
        },
    ],
}
```

An upgraded Potion of Regeneration:

```js no-check
{
    name: "minecraft:potion",
    displayName: "Potion of Regeneration",
    potionEffects: [
        {
            name: "minecraft:regeneration",
            displayName: "Regeneration II",
            duration: 22.5,
            potency: 2,
        },
    ],
}
```

## Map colour
The colour the item's block form will appear on the map, if specified.

 - `mapColour?: number`: The colour of the block, as an RGB hex value.
 - `mapColor?: number`: The color of the block, as an RGB hex value.

The map colour is just returned as a plain number (e.g. `9923917` for dirt). The `color` module turns it into a
`Color` with its channels:

```js
import { Color } from 'color';
import turtle from 'turtle';

let item = turtle.getItemDetail(1, true);
if (item?.mapColor !== undefined) {
    let color = Color.from(item.mapColor);
    console.log(color.toString(), color.r, color.g, color.b); // "#976d4d" 151 109 77
}
```

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    mapColour: 14188339,
    mapColor: 14188339,
}
```

## Components
The [components][item components] that make the stack differ from a plain item of its kind (another mod's tool mode,
a shulker box's contents), as they are saved:

 - `components?: { [id: string]: unknown }`: Each component's value by its id: objects, arrays, numbers, strings and
   booleans.
 - `componentsOmitted?: string[]`: The ids of components that could not be shown: deeper than 16 levels, more than 1024
   values (4096 for the whole item), or not saved as plain data.
 - `componentsRemoved?: string[]`: The ids of default components of the item that this stack removed (`!minecraft:food`
   in a command), so an apple without `minecraft:food` cannot be eaten.

Components in the item component tag `cc_polyglot:hidden_item_components` are never shown, nor named: by default keys
(`minecraft:lock`), loot seeds, `minecraft:custom_data` and the data of an entity or block the item places. A server
can turn components off with `item_components` in `cc_polyglot-server.toml`.

### Example
A damaged, renamed diamond sword:

```js no-check
{
    name: "minecraft:diamond_sword",
    count: 1,
    components: {
        "minecraft:custom_name": "Edge",
        "minecraft:damage": 5,
    },
}
```

[item components]: https://minecraft.wiki/w/Data_component_format "Data component format on the Minecraft Wiki"
[item ids]: https://minecraft.wiki/w/Java_Edition_data_values#Items "Java Edition data values on the Minecraft Wiki"
[item tags]: https://minecraft.wiki/w/Item_tag_%28Java_Edition%29 "Item tags on the Minecraft Wiki"
[effect ids]: https://minecraft.wiki/w/Java_Edition_data_values#Effects "Java Edition data values on the Minecraft Wiki"
[enchantment ids]: https://minecraft.wiki/w/Java_Edition_data_values#Enchantments "Java Edition data values on the Minecraft Wiki"
