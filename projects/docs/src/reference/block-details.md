---
title: Block details
---

<!--
SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Block details
Several functions in CC: Polyglot describe a block in the world as a plain object: `turtle.inspect()` (and
`inspectUp()` / `inspectDown()`, `null` when there is no block), and `commands.getBlockInfo()` /
`getBlockInfos()` on command computers. This page lists the fields those objects may have. The TypeScript types are
`BlockDetail` and, for `commands`, `BlockInfo`.

Other mods can add their own fields, so a program should not assume that a field it does not know about is missing.

## Basic information
Block information will *always* contain:
 - `name: string`: The namespaced ID for this block, e.g. `minecraft:dirt`. See [the Minecraft wiki][block ids] for a
   list of vanilla block IDs.
 - `state: { [property: string]: string | number | boolean }`: The block state's properties.

`commands.getBlockInfo()` also has `nbt?: object`, the data of the block entity, if the block has one.

### Example
A fully hydrated block of farmland:

```js no-check
{
    name: "minecraft:farmland",
    state: {
        moisture: 7,
    },
}
```

An extended piston, facing upwards:

```js no-check
{
    name: "minecraft:piston",
    state: {
        facing: "up",
        extended: true,
    },
}
```

## Block tags
The [tags][block tags] a block has.

 - `tags: { [tag: string]: boolean }`: The set of tags for this block. This is a mapping of tag name to `true`.

While the representation of tags is a little more complicated than a single list, this makes it very easy to check if a
block has a certain tag:

```js
import turtle from 'turtle';

/** Whether the block in front of the turtle is a log. */
function isLog() {
    return turtle.inspect()?.tags['minecraft:logs'] === true;
}
```

### Example
A fully hydrated block of farmland:

```js no-check
{
    name: "minecraft:farmland",
    state: { /* … */ },
    tags: {
        "minecraft:mineable/shovel": true,
    },
}
```

## Map colour
The colour the block will appear on the map, if specified.

 - `mapColour?: number`: The colour of the block, as an RGB hex value.
 - `mapColor?: number`: The color of the block, as an RGB hex value.

The map colour is just returned as a plain number (e.g. `9923917` for farmland). The `color` module turns it into a
`Color` with its channels:

```js
import { Color } from 'color';
import turtle from 'turtle';

let block = turtle.inspect();
if (block?.mapColor !== undefined) {
    let color = Color.from(block.mapColor);
    console.log(color.toString(), color.r, color.g, color.b); // "#976d4d" 151 109 77
}
```

### Example
A fully hydrated block of farmland:

```js no-check
{
    name: "minecraft:farmland",
    state: { /* … */ },
    mapColour: 9923917,
    mapColor: 9923917,
}
```

[block ids]: https://minecraft.wiki/w/Java_Edition_data_values#Blocks "Java Edition data values on the Minecraft Wiki"
[block tags]: https://minecraft.wiki/w/Block_tag_%28Java_Edition%29 "Block tags on the Minecraft Wiki"
