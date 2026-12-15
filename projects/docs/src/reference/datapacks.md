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

## Turtle upgrades {#turtle-upgrades}
A turtle upgrade is a JSON file at `data/<namespace>/cc_polyglot/turtle_upgrade/<name>.json`; its id is
`<namespace>:<name>`. The file names the upgrade's `type` and that type's settings. Modems, speakers, compasses,
crafting tables and equipment go into a turtle's module slots; tools and the mechanical hand are what the turtle digs
and uses with. A datapack overrides one of the
mod's upgrades by putting a file at the same path.

```json
{
    "type": "cc_polyglot:tool",
    "item": "minecraft:iron_pickaxe",
    "adjective": { "translate": "upgrade.cc_polyglot.diamond_pickaxe.adjective" },
    "allowEnchantments": true
}
```

| Type | Settings |
|---|---|
| `cc_polyglot:tool` | A tool: see [tools](#tools) |
| `cc_polyglot:generic_tool` | Any other mod's tool (an item with the `minecraft:tool` component or in `c:tools`), also a module (a `turtle_module` device) when it holds items, fluids or energy; `item`: the items shown for it |
| `cc_polyglot:equipment` | Any item that holds items, fluids or energy (shulker boxes, the tank and multi-tank, batteries); `item`: the items shown for it, which count even without such a capability |
| `cc_polyglot:hand` | The mechanical hand; `item` |
| `cc_polyglot:wireless_modem` | `item`, and `advanced` (`true`: an ender modem with unlimited range) |
| `cc_polyglot:speaker`, `cc_polyglot:compass`, `cc_polyglot:workbench` | `item`: the item that is the module |

### Tools {#tools}
| Setting | Meaning |
|---|---|
| `item` | The tool item (required) |
| `adjective` | The text component the turtle's name gets, such as "Mining" (required) |
| `damageMultiplier` | How much harder the turtle hits than the tool's damage (default 3) |
| `allowEnchantments` | Whether an enchanted tool can be equipped (default `false`) |
| `consumeDurability` | `never`, `when_enchanted` or `always`; without it the server's `turtle.tool_durability` setting applies |
| `breakable` | A block tag: the tool breaks only those blocks (the shears use `cc_polyglot:turtle_shears_harvestable`) |

The items in a turtle's upgrade slots, which change its attributes (energy, speed), are defined by data as well: see
[upgrades and attributes](upgrades.md).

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
| `turtle_tool_excluded` | item | Tools a turtle never equips as a tool (ranged weapons, fishing rods, shields by default) |
| `turtle_equipment_excluded` | item | Items that are never modules, although they hold items, fluids or energy (turtles, pocket computers) |
| `turtle_hand_cannot_use` | item | Items the mechanical hand refuses to use because one has to aim them |
| `turtle_can_place` | item | Items `turtle.place()` may use (right-click) |
| `turtle_hand_cannot_use` | block | Blocks the mechanical hand does not interact with (a bed): it uses the item against them instead |
| `turtle_can_use` | block | Blocks `turtle.place()` may right-click |
| `turtle_always_breakable` | block | Blocks every turtle tool breaks |
| `turtle_shovel_harvestable`, `turtle_sword_harvestable`, `turtle_hoe_harvestable`, `turtle_shears_harvestable` | block | What the tools of these kinds break |
| `peripheral_hub_ignore` | block | Blocks a wired modem's peripheral hub leaves out |
| `hidden_item_components` | data component type | Item components the [item details](item-details.md) never show (keys, loot seeds, custom data) |
