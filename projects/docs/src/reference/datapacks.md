---
title: Datapacks
description: "What a datapack can change: turtle and pocket upgrades, turtle overlays, and the tags that steer turtles and item details."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Datapacks
Much of what turtles and pocket computers can do is data: a datapack (or a mod's data) can add upgrades, change the
ones there are, and steer turtles through tags, without any code.

## Turtle modules {#turtle-modules}
A turtle module is a JSON file at `data/<namespace>/cc_polyglot/turtle_upgrade/<name>.json`; its id is
`<namespace>:<name>`. The file names the module's `type` and that type's settings; modules go into a turtle's module
slots. A datapack overrides one of the mod's modules by putting a file at the same path.

```json
{ "type": "cc_polyglot:wireless_modem", "item": "cc_polyglot:wireless_modem_advanced", "advanced": true }
```

| Type | Settings |
|---|---|
| `cc_polyglot:equipment` | Any item that holds items, fluids or energy (shulker boxes, the tank and multi-tank, batteries); `item`: the items shown for it, which count even without such a capability |
| `cc_polyglot:wireless_modem` | `item`, and `advanced` (`true`: an ender modem with unlimited range) |
| `cc_polyglot:speaker`, `cc_polyglot:compass`, `cc_polyglot:workbench` | `item`: the item that is the module |

Tools are no modules: a turtle holds them in its [hands](../api/turtle.md#equip), as a player does. The items in a
turtle's upgrade slots, which change its attributes (energy, speed) or give it hands, are defined by data as well: see
[upgrades and attributes](upgrades.md).
How an item looks on a turtle is part of the resources, not the data: see [turtle looks](turtle-looks.md).

## Pocket upgrades {#pocket-upgrades}
Pocket upgrades live at `data/<namespace>/cc_polyglot/pocket_upgrade/<name>.json` and work the same way. The types
are `cc_polyglot:wireless_modem` (`item`, `advanced`), `cc_polyglot:speaker` and `cc_polyglot:compass` (`item`; the
mod has one for the compass and one for the recovery compass).

## Turtle overlays {#turtle-overlays}
An overlay is a cosmetic model drawn over a turtle, at `data/<namespace>/cc_polyglot/turtle_overlay/<name>.json`:

```json
{ "model": "cc_polyglot:block/turtle_rainbow_overlay", "show_elf_overlay": true }
```

`model` is the overlay's block model; `show_elf_overlay` says whether the Christmas elf may be drawn on top of it.

## Tags {#tags}
Tags of the namespace `cc_polyglot` that a datapack can extend:

| Tag | Kind | What it does |
|---|---|---|
| `turtle_equipment_excluded` | item | Items that are never modules, although they hold items, fluids or energy (turtles, pocket computers) |
| `pocket_equipment_excluded` | item | Items that are never pocket computer equipment, although they hold items, fluids or energy |
| `turtle_hand_cannot_hold` | item | Items a turtle's hand cannot hold because one has to aim them, besides bows, crossbows, tridents and anything thrown |
| `turtle_hand_cannot_use` | block | Blocks a turtle's hand does not interact with (a bed, a respawn anchor): it uses the item against them instead |