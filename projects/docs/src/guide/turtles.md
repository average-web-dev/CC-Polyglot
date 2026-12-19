---
title: Turtles
description: "Robots that move, dig, build and craft: the turtle programs, and programming a turtle yourself."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Turtles
A turtle is a computer that moves. It digs and places blocks, attacks, carries 9 slots of items (16 on an advanced turtle, 25 on a netherite one), and does with the
items in its hands what a player does with them. It runs the same shell and programs as any computer, plus its own.

## Hands
A turtle gets two hands from the mechanical hand, an upgrade: craft it next to a turtle, or put it into an upgrade
slot on the turtle's screen. A hand holds a stack of anything one does not aim with: a pickaxe to dig, a sword to
fight, shears, a hoe, a bucket, seeds, torches, blocks to place. `equip right 0` puts the stack of slot 0 into the
right hand (whatever the hand held goes into that slot), `unequip right` takes it out again; the screen has a slot
for each hand too, and crafting a tool next to a turtle with hands puts it into a free hand (the left one first). The right hand is the
main hand, the left one the other hand, as a player's. The turtle is named after its tool: a "Mining Turtle" holds a
pickaxe.

`turtle.dig()` breaks the block in front with the hand that digs it best, `turtle.use()` right-clicks with the right
hand and then the left (till dirt, place a block, fill a bucket, flip a lever), `turtle.attack()` hits; each takes a
hand to use instead (`turtle.use('left')`). A turtle digs only what its item harvests, as a player: stone needs a
pickaxe.

## Tiers
A turtle comes in three tiers. A normal turtle has 9 inventory slots and one upgrade slot, an advanced turtle 16 slots
and four upgrade slots, and holds and moves more energy. A netherite turtle is smithed from an advanced one at a
smithing table (a netherite upgrade template and a netherite ingot): it keeps everything it holds, gets 25 slots and
eight upgrade slots, and as an item it survives fire and lava. Pocket computers have the same tiers and upgrade slots.

## Crafting
A crafting table in one of the turtle's upgrade slots gives it a 3 × 3 crafting grid of its own, apart from its
inventory. Players fill it on the "Crafting" page of the turtle's screen; the `craft` program keeps a pattern there and
crafts it from the inventory (`craft --load` lays the inventory's top-left 3 × 3 into an empty grid first); a program
moves items with `turtle.toGrid`, `fromGrid` and `clearGrid` and crafts with `turtle.craft`. A pocket computer with the
crafting upgrade has such a grid too ([`player.craft`](../api/player.md#craft)).

## Modules, upgrades and energy
A turtle has module slots, two on every tier: a crafting table to craft, a modem to talk to other computers, a speaker,
a compass, a shulker box, a tank (or a multi-tank for several fluids) or a battery to carry more. Put the item into the
turtle's inventory and run `equip` (or `equip module 3` for slot 3; slots count from 0); `unequip` takes a module
out again, by its device name or its module slot. Crafting the item next to a turtle plugs it in as well, and so does
the turtle's screen: its "Modules & Upgrades" page (the tab below the sidebar) has the module slots and the upgrade
slots, whose items change what the turtle can do (see [upgrades and attributes](../reference/upgrades.md)). A
module's device is on no side, so the blocks to the left and right of the turtle stay reachable as `left` and
`right`.

Moving costs energy (FE); `energy` shows how much the turtle holds, and a turtle item shows its energy in its
tooltip. Fuel burns in the turtle's burner, a slot of its own outside the inventory that hoppers and pipes never
reach. Nothing burns by itself: an item is lit, and its energy comes in over its burn time (a coal: 8,000 FE over 160
ticks, 8 seconds; an advanced turtle burns twice as fast). `refuel` burns a fuel item from the selected slot that way
and waits for it, or discharges a battery there into the turtle in the burner. `refuel all` fills the turtle up from
everything it has: fuel items, batteries and other energy items in the inventory and lava from tank modules
(energy tools are left alone). `refuel --tank` takes from the tanks only,
`refuel --status` shows the burner. In the turtle's screen the burner is the slot under the flame, below the
upgrades: shift-clicking puts fuel and energy items there first, the flame shows what is left of the burning item and
the bar next to the slots the turtle's energy. A program fills the burner with `turtle.fillBurner` and lights it with
`turtle.burn`; a tank module burns lava with `burn` or feeds the burner with `feedBurner`. To keep the burner going
by itself, switch on `config set turtle.autoBurn true`: the `auto-burn` service then lights whatever fuel is in the
burner whenever it is idle. A broken turtle keeps its burner and a flame in it. Energy blocks of other mods can charge a
turtle too, and `turtle.absorbEnergy` pulls energy from the block next to it. A turtle is also an energy item: a
charger of another mod (a Mekanism energy cube, say) charges or empties it in its slot, and it keeps that energy when
it is placed.

A tank module is reachable from outside: pipes and pumps fill it through the turtle's sides, and a bucket fills or
empties it with a right click on the turtle. Which side may fill or drain a tank, and how fast, its device decides
(`setFillRate`, `setDrainRate`): by default every side may fill it and none may drain it.

By default a turtle holds 400,000 FE and an advanced turtle 2,000,000 FE, and a move costs 20 FE: 20,000 and 100,000
moves on a full charge. Burning fuel is the emergency generator for the road: a coal gives 8,000 FE (400 moves), a
third of what a generator of another mod makes of it, so charging from an energy network pays off. A turtle takes
and gives at most 2,000 FE a tick, an advanced one 10,000, so either is full after about 10 seconds; that holds placed
and as an item. These are only
defaults: a server can change every one of them, and how fast a new turtle charges and discharges on each side, in
the `turtle` section of `cc_polyglot-server.toml`. With `need_fuel = false` only moving is free: a turtle still
stores energy and uses it for everything else, such as charging its tools.

## Batteries

A battery module (an item that holds energy, plugged in like a tank) is part of the turtle: `getEnergy()` and
`getEnergyCapacity()` are the sums of the turtle's own store and its batteries', and so are the charge and discharge
rates. Energy coming in or going out is shared out by capacity, so the turtle and its batteries keep the same fill
ratio; a battery just plugged in is evened out over the next ticks (with the turtle at the turtle's own rate, with the
other battery at the batteries' rates). The rate a program sets for a side (`setChargeRate`, `setDischargeRate`) caps
that side only. Energy tools (another mod's drill) never count: they charge themselves from the turtle as they work.
A turtle item shows the sum in its tooltip, and a charger fills its batteries along with it. A pocket computer has
no store of its own: its energy is the sum of its batteries (`pocket.getEnergy()`), from which the charger upgrade
charges the player's items.

A battery is as fast as its item says. Item energy APIs (NeoForge's `IEnergyStorage`, Tech Reborn Energy on Fabric)
have no call for an item's rate, so the turtle offers the item everything and looks at what it takes: an item that
takes less than it has room for (or gives less than it holds) shows its rate; one that takes all it has room for shows
none, and counts with the turtle's own maximum rate (as an item that reports `Integer.MAX_VALUE` or no limit at all
does). Tested with the test mod's `cctest:battery` and the stacking `cctest:energy_cell` (10,000 FE each; no limit on
NeoForge, a rate of their capacity on Fabric, so both count with the turtle's rate). Batteries of other mods are yet to
be tried.

## The turtle programs
| Command | What it does |
|---|---|
| `go forward 3`, `go up 2 left f` | Move: forward (f), back (b), up (u), down (d), left (l), right (r). |
| `turn left`, `turn right 2` | Turn on the spot. |
| `tunnel 20` | Dig a tunnel, 1 wide and 2 high; `-t` places torches. |
| `excavate 5` | Dig a 5 × 5 pit down to bedrock and bring everything up. |
| `stripmine` | Dig a pattern of tunnels and mine the ores along them. |
| `craft` | Craft the pattern in the turtle's crafting grid again and again, refilling it from the inventory (needs the crafting upgrade). |
| `refuel` | Burn fuel or discharge a battery from the selected slot in the burner; `refuel all`, `refuel --until 1000`, `refuel --status`. |
| `energy` | Show the energy level; `energy --json` for scripts. |

Each has `--help` and a `man` page.

## Programming a turtle
The `turtle` module is the turtle's body. Every action blocks until it is done:

```ts
import turtle from 'turtle';

for (let i = 0; i < 10; i++) {
    turtle.dig();
    turtle.forward();
    turtle.digUp();
}
turtle.turnLeft();
turtle.turnLeft();
```

An action has three outcomes. It did something: `dig()` returns `true`. There was nothing to do: `dig()` in front of air
returns `false`, `suck()` returns `0` items. The world refused: the turtle cannot move because a block is in the way, it
has no fuel, the block is unbreakable. Then the action throws an error whose `code` says why
(`ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, `ERR_TURTLE_UNBREAKABLE`, …). A program that does not catch it stops
with that error; catch only what you can handle:

```ts
import turtle from 'turtle';

function forward(): void {
    while (true) {
        try {
            turtle.forward();
            return;
        } catch (e) {
            if ((e as { code?: string }).code !== 'ERR_TURTLE_OBSTRUCTED') throw e;
            // Something is in the way: dig it, or hit what stands there.
            if (!turtle.dig()) turtle.attack();
        }
    }
}

forward();
```

`turtle.select(slot)`, `getItemDetail()`, `transferTo()`, `drop()` and `suck()` handle the inventory, `inspect()` looks
at the block in front, `inspectEntity()` at the animal or mob there, `getEnergy()` tells how much energy is left. `man turtle` lists all of them, with the error codes.

`turtle` only exists on turtles: [Modules](modules.md#modules-of-a-device) shows how a program for any computer loads it.
