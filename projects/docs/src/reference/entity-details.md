---
title: Entity details
---

<!--
SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Entity details
Some functions in CC: Polyglot (such as `commands.getEntities()` on command computers) describe an entity as a plain
object. This page lists the fields those objects may have. The TypeScript type is `EntityDetail`.

Other mods can add their own fields, so a program should not assume that a field it does not know about is missing.

```js
import commands from 'commands';

for (let entity of commands.getEntities('@e[type=minecraft:creeper,distance=..32]')) {
    console.log(`${entity.displayName}: ${entity.health} / ${entity.maxHealth}`);
}
```

## Basic information
Entity information will *always* contain:
 - `name: string`: The namespaced ID for this entity, e.g. `minecraft:player`. See [the Minecraft wiki][entity ids] for a
   list of vanilla entity IDs.

### Example
A creeper:

```js no-check
{
    name: "minecraft:creeper",
}
```

## Display information
The display name of the entity.

 - `displayName: string`: The translated display name of the entity. This uses the *server's* language. This will
   typically be English on multi-player servers, and your current language on single player.

### Example
A creeper:

```js no-check
{
    name: "minecraft:creeper",
    displayName: "Creeper",
}
```

## Health
The health of a living entity (a mob or a player; missing for other entities, such as items or minecarts).

 - `health?: number`: The current health of the entity.
 - `maxHealth?: number`: The maximum health of the entity.

### Example
A player at max health:

```js no-check
{
    name: "minecraft:player",
    displayName: "Alex",
    health: 20,
    maxHealth: 20,
}
```

## Entity tags
The [tags][entity tags] an entity of this type has.

 - `tags: { [tag: string]: boolean }`: The set of tags for this entity. This is a mapping of tag name to `true`.

[entity ids]: https://minecraft.wiki/w/Java_Edition_data_values#Entities "Java Edition data values on the Minecraft Wiki"
[entity tags]: https://minecraft.wiki/w/Entity_type_tag_%28Java_Edition%29 "Entity type tags on the Minecraft Wiki"
