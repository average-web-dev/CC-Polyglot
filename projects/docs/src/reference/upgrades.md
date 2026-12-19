---
title: Upgrades and attributes
description: "Upgrade definitions as data: the items that change a turtle's attributes from its upgrade slots, the attributes, the operations and the base values."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Upgrades and attributes
A turtle has **attributes**: numbers such as how much energy it holds or how many ticks a move takes. Each starts from
a base value of the turtle's tier, set in the server config. **Upgrades** change them: items in the turtle's upgrade
slots, like the cards in a PC. A normal turtle has one upgrade slot, an advanced turtle four and a netherite turtle
eight. The tier also sets the size of the turtle's inventory: 9 slots (3 × 3) on a normal turtle, 16 (4 × 4) on an
advanced one, 25 (5 × 5) on a netherite one. A netherite turtle is smithed from an advanced one with a netherite
upgrade template and a netherite ingot; it keeps everything it holds.

What an item does as an upgrade is data, so a datapack or another mod can make any item an upgrade. A turtle's modules (modems,
items that hold something) are something else: see [datapacks](datapacks.md#turtle-modules).

Players put upgrades in and take them out on the "Modules & Upgrades" page of the turtle's screen; another computer
does it through the [`turtle`](../api/devices/turtle.md) device. A turtle never changes its own upgrades, and an
upgrade whose module slots still hold modules, whose hands or whose crafting grid still hold items, cannot be taken
out.

Pocket computers have upgrade slots as well, one on a normal pocket computer, four on an advanced one and eight on a
netherite one, smithed like the turtle. Smithing keeps its id, files, modules and upgrades, but a pocket computer that
is running restarts, as its computer is replaced by one of the new tier. Players change the upgrades on the modules
page of the pocket computer's screen or by crafting; nothing else reaches them. Of the
attributes below a pocket computer has only `module_slots`. CC: Polyglot ships two pocket upgrades:

| Upgrade | Item | What it does |
|---|---|---|
| `cc_polyglot:player` | Armour stand (for now) | Lets the [`player`](../api/player.md) module act on the player carrying the pocket computer |
| `cc_polyglot:charger` | Pocket Charger | Charges the player's items from the batteries among the modules ([`player.chargeItem`](../api/player.md#chargeItem)) |

## Upgrade definitions {#definitions}
An upgrade definition is a JSON file at `data/<namespace>/cc_polyglot/upgrade/<name>.json`; its id is
`<namespace>:<name>`.

```json
{
    "item": "mymod:big_battery",
    "carriers": ["turtle", "pocket"],
    "modifiers": [
        { "attribute": "cc_polyglot:energy_capacity", "operation": "add_multiplied_base", "amount": 4.0 },
        { "attribute": "cc_polyglot:charge_rate", "operation": "add_value", "amount": 5000 }
    ]
}
```

| Field | Meaning |
|---|---|
| `item` | The items that are this upgrade: an id, a tag (`"#mymod:batteries"`) or a list of ids (required) |
| `carriers` | What the upgrade fits: `"turtle"`, `"pocket"`, or both (required, at least one) |
| `modifiers` | How it changes attributes: a list of `{ attribute, operation, amount }` (default none) |
| `hook` | The id of code the upgrade runs while it is fitted (optional; see [hooks](#hooks)) |

An upgrade slot holds one item. The same upgrade in two slots counts twice. When several definitions name an item for
the same kind of carrier, the first by id applies, and the log warns about it once.

A definition that names an unknown attribute or hook is an error: the world does not load, and the log names the file,
as with other datapack registries. A pack for another mod's items can use its loader's load conditions.

## Operations {#operations}
The operations are Minecraft's attribute operations, applied in Minecraft's order, over all the upgrades of a carrier:

1. `add_value`: the amounts are added to the base value.
2. `add_multiplied_base`: the base value times each amount is added (`1.0` adds the base once more).
3. `add_multiplied_total`: the result is multiplied by 1 + each amount (`-0.5` halves it, `1.0` doubles it).

The result is rounded down to a whole number and kept within the attribute's range.

## Attributes {#attributes}
| Attribute | What it is | Normal turtle | Advanced turtle | Netherite turtle | Range |
|---|---|---|---|---|---|
| `cc_polyglot:energy_capacity` | The energy the turtle's own store holds, in FE | `normal_energy_capacity` (400,000) | `advanced_energy_capacity` (2,000,000) | `netherite_energy_capacity` (10,000,000) | 0 – 2³¹ − 1 |
| `cc_polyglot:charge_rate` | The most energy the own store takes in a tick (FE/t) | `normal_max_charge_rate` (2,000) | `advanced_max_charge_rate` (10,000) | `netherite_max_charge_rate` (50,000) | 0 – 2³¹ − 1 |
| `cc_polyglot:discharge_rate` | The most energy the own store gives out in a tick (FE/t) | `normal_max_discharge_rate` (2,000) | `advanced_max_discharge_rate` (10,000) | `netherite_max_discharge_rate` (50,000) | 0 – 2³¹ − 1 |
| `cc_polyglot:burn_rate` | The energy the burner gives per tick while an item burns (FE/t) | `normal_burn_rate` (50) | `advanced_burn_rate` (100) | `netherite_burn_rate` (200) | 0 – 2³¹ − 1 |
| `cc_polyglot:energy_per_move` | The energy a move costs (FE) | `normal_energy_per_move` (20) | `advanced_energy_per_move` (20) | `netherite_energy_per_move` (20) | 0 – 2³¹ − 1 |
| `cc_polyglot:move_ticks` | How long a move takes, in ticks | `normal_move_ticks` (8) | `advanced_move_ticks` (8) | `netherite_move_ticks` (8) | 1 – 1200 |
| `cc_polyglot:turn_ticks` | How long a turn takes, in ticks | `normal_turn_ticks` (8) | `advanced_turn_ticks` (8) | `netherite_turn_ticks` (8) | 1 – 1200 |
| `cc_polyglot:action_ticks` | How long any other action takes (placing, attacking, a tool's swing, a wait), in ticks | `normal_action_ticks` (8) | `advanced_action_ticks` (8) | `netherite_action_ticks` (8) | 1 – 1200 |
| `cc_polyglot:module_slots` | The module slots of a [turtle](../api/turtle.md#equipModule) or a [pocket computer](../api/pocket.md#equipModule) | 2 | 2 | 2 | 0 – 32 |

The base values are the server options in the `turtle` section of `cc_polyglot-server.toml` (defaults in brackets). The
netherite defaults are provisional and may still change before the first release.
Digging takes its own time (`dig_speed`), whatever `action_ticks` says.

A turtle's scripts see the results: `turtle.getEnergyCapacity()`, `getMaxChargeRate()`, `getMaxDischargeRate()`,
`getEnergyPerMovement()` and the burner's `getBurner().rate`. A turtle as an item has the capacity and rates of the
upgrades it carries. When the capacity drops (an upgrade comes out), the energy over the new capacity is lost.

## Hooks {#hooks}
Some upgrades do more than change numbers: a hook is code, registered by a mod under an id, that the upgrade names with
`hook`. It is told when the upgrade is fitted (or the turtle loaded with it), when it is removed (or the turtle
unloaded), and is called every tick in between. CC: Polyglot's own are `cc_polyglot:hands`, whose upgrade gives the
turtle [hands](../api/turtle.md#equip) (the mechanical hand, `cc_polyglot:mechanical_hand`), `cc_polyglot:crafting`,
whose upgrade gives a turtle or a pocket computer a crafting grid (`cc_polyglot:crafting_table`, a crafting table; see
[`turtle.craft`](../api/turtle.md#craft) and [`player.craft`](../api/player.md#craft)), and, for pocket computers
only, `cc_polyglot:player` and `cc_polyglot:charger`, what its pocket upgrades of those names do; a datapack may make
another item one of them. Mods register their own through the mod's API once it is public.
