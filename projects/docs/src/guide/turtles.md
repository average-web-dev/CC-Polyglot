---
title: Turtles
description: "Robots that move, dig, build and craft: the turtle programs, and programming a turtle yourself."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Turtles
A turtle is a computer that moves. It digs and places blocks, attacks, carries 16 slots of items, and does with its
tools what a player does with them. It runs the same shell and programs as any computer, plus its own.

## Tools and energy
A turtle has two sides for upgrades: a pickaxe to dig, a sword to fight, a crafting table to craft, a modem to talk to
other computers, a shulker box, a tank (or a multi-tank for several fluids) or a battery to carry more. Put the item into the turtle's inventory and run
`equip` (or `equip 3 left` for slot 3 on the left; slots count from 0 to 15).

Moving costs energy (FE); `energy` shows how much the turtle holds, and a turtle item shows its energy in its
tooltip. Fuel burns in the turtle's burner, a slot of its own outside the inventory that hoppers and pipes never
reach. Nothing burns by itself: an item is lit, and its energy comes in over its burn time (a coal: 8,000 FE over 160
ticks, 8 seconds; an advanced turtle burns twice as fast). `refuel` burns a fuel item from the selected slot that way
and waits for it, or discharges a battery there into the turtle in the burner. `refuel all` fills the turtle up from
everything it has: fuel items, batteries and other energy items in the inventory, equipped batteries and lava from
equipped tanks (energy tools are left alone). `refuel --battery` and `refuel --tank` take from one source only,
`refuel --status` shows the burner. In the turtle's screen the burner is the slot under the flame, below the
upgrades: shift-clicking puts fuel and energy items there first, the flame shows what is left of the burning item and
the bar next to the slots the turtle's energy. A program fills the burner with `turtle.fillBurner` and lights it with
`turtle.burn`; an equipped tank burns lava with `burn` or feeds the burner with `feedBurner`. To keep the burner going
by itself, switch on `config set turtle.autoBurn true`: the `auto-burn` service then lights whatever fuel is in the
burner whenever it is idle. A broken turtle keeps its burner and a flame in it. Energy blocks of other mods can charge a
turtle too, and `turtle.absorbEnergy` pulls energy from the block next to it. A turtle is also an energy item: a
charger of another mod (a Mekanism energy cube, say) charges or empties it in its slot, and it keeps that energy when
it is placed.

An equipped tank is reachable from outside: pipes and pumps fill it through the turtle's sides, and a bucket fills or
empties it with a right click on the turtle. Which side may fill or drain a tank, and how fast, its device decides
(`setFillRate`, `setDrainRate`): by default every side may fill it and none may drain it.

By default a turtle holds 400,000 FE and an advanced turtle 2,000,000 FE, and a move costs 20 FE: 20,000 and 100,000
moves on a full charge. Burning fuel is the emergency generator for the road: a coal gives 8,000 FE (400 moves), a
third of what a generator of another mod makes of it, so charging from an energy network pays off. A turtle takes
and gives at most 2,000 FE a tick, an advanced one 10,000, so either is full after about 10 seconds; that holds placed,
as an item and for an equipped battery's `pushEnergyToTurtle` / `pullEnergyFromTurtle`. These are only
defaults: a server can change every one of them, and how fast a new turtle charges and discharges on each side, in
the `turtle` section of `cc_polyglot-server.toml`. With `need_fuel = false` only moving is free: a turtle still
stores energy and uses it for everything else, such as charging its tools.

## The turtle programs
| Command | What it does |
|---|---|
| `go forward 3`, `go up 2 left f` | Move: forward (f), back (b), up (u), down (d), left (l), right (r). |
| `turn left`, `turn right 2` | Turn on the spot. |
| `tunnel 20` | Dig a tunnel, 1 wide and 2 high; `-t` places torches. |
| `excavate 5` | Dig a 5 × 5 pit down to bedrock and bring everything up. |
| `stripmine` | Dig a pattern of tunnels and mine the ores along them. |
| `craft` | Craft the recipe laid out in the inventory (needs a crafting table). |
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
