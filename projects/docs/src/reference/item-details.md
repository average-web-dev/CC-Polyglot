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
`turtle.getModules()`, and the `list()` / `getItemDetail()` methods of every `inventory` device (a chest, a barrel,
another mod's storage, a shulker box in a turtle's module slot). This page lists the fields those
objects may have. The TypeScript types are `ItemBasicDetail` and `ItemDetail`.

An inventory's `list()` only returns the [basic information](#basic-information). `turtle.getItemDetail()` returns
everything below except the [components](#components), the [tooltip](#tooltip) and the fields other mods add, and it
returns at once. With its `detailed` flag it adds those three, as do an inventory's `getItemDetail()` and a turtle's
`getModules()`; these wait for the next server tick, as the tooltip and other mods' fields are written on the
server thread. An empty slot is `null`.

```js
import turtle from 'turtle';
import peripheral from 'peripheral';

// The selected slot of a turtle, then slot 2 with its components and tooltip.
let item = turtle.getItemDetail();
let detailed = turtle.getItemDetail(2, true);

// A chest next to the computer, or behind a wired modem. Slots count from 0; list() is a Map.
let [chest] = peripheral.find('inventory');
for (let [slot, stack] of chest.list()) {
    console.log(`${slot}: ${stack.count} × ${stack.name}`);
}
let first = chest.getItemDetail(0);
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

 - `tags: Set<string>`: The set of tags for this item (in Lua a table mapping each tag name to `true`).

A set makes it very easy to check if an
item has a certain tag:

```js
import turtle from 'turtle';

/**
 * Whether the item in the given slot of the turtle is a log.
 * @param {number} slot
 */
function isLog(slot) {
    return turtle.getItemDetail(slot, true)?.tags?.has('minecraft:logs') === true;
}
```

### Example
A stack of Stripped Acacia Logs:

```js no-check
{
    name: "minecraft:stripped_acacia_log",
    count: 32,
    tags: Set(3) {
        "minecraft:acacia_logs",
        "minecraft:logs",
        "minecraft:logs_that_burn",
    },
}
```

## Item groups
The creative tabs this item appears on:

 - `itemGroups: { id: string | null, displayName: string }[]`: The item groups this item appears on, each with its id and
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

A turtle charges from such an item in its burner (`turtle.setBurnerMode('discharge')`, or `refuel`).

## What an item holds
An item that holds items, fluids or energy (a shulker box, another mod's backpack, a bucket, a tank, a battery) says
which:
 - `holds?: { items: boolean, fluids: boolean, energy: boolean }`: As a turtle's module, such an item is an
   `inventory`, `fluid_storage` or `energy_storage` device. `excavate` and `stripmine` put what they dig into the
   items that hold items.

## Block
An item that places a block (dirt, glass, a torch, redstone dust) names that block, also without the `detailed` flag:
 - `block?: { name: string, falls: boolean }`: The block's id, which may differ from the item's (redstone dust places
   `minecraft:redstone_wire`), and whether the block falls when nothing holds it up (sand, gravel, concrete powder,
   anvils). Missing for an item that places no block: tools, buckets, food, spawn eggs.

```js
import turtle from 'turtle';

// Build a pillar only from blocks that stay where they are put.
let block = turtle.getItemDetail()?.block;
if (block !== undefined && !block.falls) {
    turtle.equip('right');
    turtle.useUp();
}
```

### Example
Redstone dust and a stack of sand:

```js no-check
{
    name: "minecraft:redstone",
    count: 12,
    block: { name: "minecraft:redstone_wire", falls: false },
}
{
    name: "minecraft:sand",
    count: 64,
    block: { name: "minecraft:sand", falls: true },
}
```

## Attributes
The attribute modifiers of an item (a sword's attack damage, armour's protection), as its tooltip shows them (`+7
Attack Damage`), hidden ones too:
 - `attributes?: { attribute: string, displayName: string, id: string, amount: number, operation: string, slot: string }[]`:
   One entry per modifier: the attribute's id (`minecraft:generic.attack_damage`) and translated name, the modifier's
   id, its amount, how it applies (`add_value`, `add_multiplied_base` or `add_multiplied_total`) and where the item must
   be (`mainhand`, `armor`, `any`, …). Missing when the item has none.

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

 - `potionEffects?: { name: string, displayName: string, potency: number | null, duration: number | null }[]`: The effects this
   item has; missing when it has none. Each potion effect has:
    - `name`: The namespaced ID for this effect, e.g. `minecraft:regeneration`. See [the Minecraft wiki][effect
      ids] for a list of vanilla effect IDs.
    - `displayName`: The translated display name for this potion effect.
    - `potency`: The potency of this effect (`2` for "Regeneration II"); `null` for the first level.
    - `duration`: How long this effect lasts, in seconds (`Infinity` for an endless one); `null` for an instant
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

let item = turtle.getItemDetail(0, true);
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
 - `componentCount: number`: How many components the item has, its kind's defaults included (`N component(s)` in an
   advanced tooltip).

The [components][item components] that make the stack differ from a plain item of its kind (another mod's tool mode,
a shulker box's contents), as they are saved; only in the detailed information:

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

## Tooltip
Only in the detailed information: the item's tooltip as a player sees it with advanced tooltips (F3 + H), one string
per line without colours. It holds what the item and other mods write there (a shulker box's contents, a book's author,
another mod's energy or mode), the enchantments, attributes, the durability and the item id.
 - `tooltip?: string[]`: The lines, the name first.

The text is in the server's language: English on a dedicated server (a mod without an English translation shows its
translation keys), the player's language in a single player world. Lines that mods add only on the client (in their
tooltip events) are missing on a dedicated server. An item whose tooltip cannot be built on the server has no
`tooltip`.

### Example
A diamond pickaxe on Fabric (NeoForge writes the attribute lines as ` 4 Attack Damage [0 + 4]`):

```js no-check
{
    name: "minecraft:diamond_pickaxe",
    count: 1,
    tooltip: [
        "Diamond Pickaxe",
        "",
        "When in Main Hand:",
        "+4 Attack Damage",
        "-2.8 Attack Speed",
        "minecraft:diamond_pickaxe",
        "9 component(s)",
    ],
}
```

[item components]: https://minecraft.wiki/w/Data_component_format "Data component format on the Minecraft Wiki"
[item ids]: https://minecraft.wiki/w/Java_Edition_data_values#Items "Java Edition data values on the Minecraft Wiki"
[item tags]: https://minecraft.wiki/w/Item_tag_%28Java_Edition%29 "Item tags on the Minecraft Wiki"
[effect ids]: https://minecraft.wiki/w/Java_Edition_data_values#Effects "Java Edition data values on the Minecraft Wiki"
[enchantment ids]: https://minecraft.wiki/w/Java_Edition_data_values#Enchantments "Java Edition data values on the Minecraft Wiki"
