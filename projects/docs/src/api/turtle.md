---
module: turtle
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

A turtle's body: moving, turning, its hands (digging, using and attacking with what they hold), its inventory
(9, 16 or 25 slots by tier), its fuel and energy, and its modules. The module exists only on turtles. Every action waits until it is done; the promise flavour
(`turtle/promises`) gives a promise instead (`turtle/async` in Lua, which waits in the task). Slots count from 0 to
one less than `getInventorySize()`, from 1 in Lua.

### Results and errors
An action has three outcomes. When there is nothing to do, it gives a value that says so: digging, attacking and
using give false (and true when they did something), dropping, sucking and moving items between slots the
number of items moved (0), inspecting nothing. When the world refuses an action, it fails with an error whose code
says why and whose message gives the reason ("Movement obstructed"):

| Code | Why |
|---|---|
| `ERR_TURTLE_OBSTRUCTED` | Something is in the way (a move, a block to place) |
| `ERR_TURTLE_NO_FUEL` | No fuel to move |
| `ERR_TURTLE_WORLD_LIMIT` | Too high or low, out of the loaded world, the world border |
| `ERR_TURTLE_PROTECTED` | A protected block or area |
| `ERR_TURTLE_UNBREAKABLE` | A block that cannot be broken (bedrock) |
| `ERR_TURTLE_TOOL` | An item that cannot do it: no tool that harvests the block, food or drink to use |
| `ERR_TURTLE_NO_HANDS` | The turtle has no hands (no mechanical hand upgrade) |
| `ERR_TURTLE_CANNOT_HOLD` | An item a hand cannot hold: one that needs aiming |
| `ERR_TURTLE_NO_SPACE` | No room for the items |
| `ERR_TURTLE_NO_RECIPE` | No recipe matches the crafting grid |
| `ERR_TURTLE_NO_CRAFTING` | The turtle has no crafting grid (no crafting upgrade) |
| `ERR_TURTLE_NOT_FUEL` | Nothing to burn, or items that neither burn nor hold energy (the burner) |
| `ERR_TURTLE_NOT_MODULE` | No item selected, or it is no module (`equipModule`) |
| `ERR_TURTLE_INTERRUPTED` | A dig stopped: the turtle moved, the block or the item in the hand changed |
| `ERR_TURTLE_BUSY` | More than 16 commands are waiting, or the burner is burning or fed by a tank |

A program that does not handle the error stops with it, which is usually right: handle only the codes the program
can do something about (a mob in the way).

### Fuel and energy
Moving costs fuel; turning and everything else is free. Fuel is energy, counted in FE. A turtle burns fuel in its
burner, a slot of its own outside the inventory that hoppers and pipes never reach: `fillBurner` moves items from the
selected slot into it (a player puts them in through the turtle's screen), and nothing burns until `burn` lights one
item. Its energy then comes in over its burn time: a furnace's burn time times 5 FE (8,000 FE for a coal; server option
`fuel_to_energy_factor`) at 50 FE per tick for a turtle and 100 for an advanced one (server options `normal_burn_rate`
and `advanced_burn_rate`), so a coal burns for 160 ticks. The flame pauses while the turtle is full. Items burn as a
furnace burns them, so other mods' fuels work, and what an item leaves (an empty bucket) stays in the burner. An item
that holds energy in the burner is charged from the turtle or discharged into it as `setBurnerMode` says. The
`turtle_burner` event says that something was put into the burner, `turtle_burnt` that a flame went out. A tank
module burns fluid in the same burner (`burn`, `feedBurner`), one flame at a time. A broken turtle keeps its burner and
a flame in it, which burns on once the turtle is placed again.

A turtle also exchanges energy with the blocks around it. Battery modules (modules that hold energy, not
energy tools) are part of the turtle: its energy, capacity and rates are the sums of its own and theirs, energy is
shared out over them by capacity so that all keep the same fill ratio, and the turtle evens out what drifted (a
battery just plugged in) every tick: with a battery at the turtle's own rates, between batteries at theirs. When
the server lets turtles move without fuel (`need_fuel = false`), only moving is free: the turtle still stores energy
and uses it for everything else (charging energy tools in its hands, exchanging it with blocks and modules), and `getEnergy()` is
always a number.

### Hands
A turtle acts with two hands, as a player does, once it has the mechanical hand upgrade (`hasHands`); without it,
`dig`, `use` and `attack` fail with `ERR_TURTLE_NO_HANDS`. A hand holds a stack of anything but items one aims with (a
bow, a crossbow, a trident, anything thrown: `ERR_TURTLE_CANNOT_HOLD`). `equip` swaps the stack in a slot with the
one in a hand, `unequip` takes it out and `getHand` tells what a hand holds; a player fills the hands through the
turtle's screen, another computer through the [`turtle`](devices/turtle.md) device. The right hand is the main hand,
the left one the other hand (a shield, a torch). The turtle is named after the tool in its left hand, else its right.

Every action names a hand or leaves the choice to the turtle. Digging is a left click, by default with the hand that
breaks the block fastest and keeps its drops (the right one on a tie). Attacking hits with the right hand, or the left
when only it holds something. Using is a right click, with the right hand and then the left: on an entity in front
first (shear a sheep, milk a cow, saddle a pig), then on the block in front, or the one behind it when the space in
front is empty (press a button, flip a lever, place a block, fill a bucket, till dirt, brush suspicious sand), then
into the empty space in front (place a block there, pour a bucket), then into the air. An empty hand uses the block
itself. As in a player's hand, the item in the hand changes (a bucket fills) and what else an action gives goes into
the inventory, else onto the ground. A use can sneak, hold the item for a number of ticks, write a sign and look
another way ([`UseOptions`](#UseOptions)). Food and drink are not used, and blocks that open a screen do nothing.

### Tools
Any item in a hand is a tool for what it does in a player's hand: a pickaxe digs stone, shears harvest leaves,
cobwebs, vines, grass and wool as themselves, a hoe tills, a shovel makes a path, an axe strips a log, a sword hits
hard. A dig breaks only what the item harvests (an iron pickaxe does not dig obsidian, an axe does not dig stone),
unless it is forced: then anything a player could break, without drops. Other mods' tools work the same way. A tool
that holds energy is charged from the turtle before every dig, attack and use and on every tick of a dig, up to its
capacity or the server's `tool_charge` (10,000 FE by default; 0 never charges).

A tool's energy is the loader's item energy: Forge Energy (`IEnergyStorage`) on NeoForge, Tech Reborn Energy on
Fabric. Most tech mods offer it for their energy tools (on NeoForge for example Thermal, Powah, Immersive Engineering,
Ender IO, Applied Energistics 2, and Mekanism with its Forge Energy compatibility switched on, as it is by default; on
Fabric Tech Reborn and Modern Industrialization). A mod with only an energy system of its own, such as GregTech's EU,
is not charged by the turtle. This list is not checked in game: a mod may
offer more or less than described.

Enchantments work as in a player's hand: Silk Touch, Fortune, Looting, Sharpness, Smite, Bane of Arthropods, Fire
Aspect, Knockback, Unbreaking and Mending, which repairs the item with the experience its work drops. Sweeping Edge
and curses have no effect. By default plain items never wear out and enchanted ones do; a server changes that with
`tool_durability` (`never`, `when_enchanted`, `always`). An item that breaks is gone from its hand, and the bus
announces `turtle_tool_broken` with the hand and the item.

### Digging takes time
A turtle breaks a block as a player with the same tool would, but in three quarters of the time: a diamond pickaxe
breaks stone in 5 ticks, deepslate in 9 and obsidian in 141, a wooden pickaxe stone in 17. Efficiency makes it
faster; Haste and water do not matter. Players see the block crack meanwhile. A dig fails when something else breaks
or replaces the block, or the item leaves the hand meanwhile; a program that ends stops its dig, and the block heals.
The server sets the pace with `dig_speed` (percent; 0 breaks every block at once).

### Modules
A turtle has module slots, two on every tier (an upgrade may add more): a modem, a speaker, a compass, or any item that holds items, fluids or energy (a shulker box, a tank, a battery) goes in as a module with
`equipModule`, by crafting it next to the turtle, through the turtle's screen or from another computer through the
[`turtle`](devices/turtle.md) device. A module's device is on no side: its name comes from `equipModule` and
`getModules`, and `"left"` and `"right"` are always the blocks beside the turtle. A module that holds items, fluids or
energy is a [`turtle_module`](devices/turtle_module.md) device, with the methods of what it holds. A compass or a
wireless modem lets the turtle tell which way it faces. Upgrades (in their own slots) change what the turtle can do,
and only another computer or a player changes them.

### Crafting
The crafting upgrade (a crafting table in an upgrade slot) gives the turtle a 3 × 3 crafting grid of its own
(`hasCrafting`). Its nine slots count row by row: the top row first. Items go in with `toGrid` and come back with
`fromGrid` and `clearGrid`; `craft` crafts with the grid as a crafting table would. Every craft uses one item of each
filled slot, what a recipe leaves (an empty bucket) stays in the grid, and the results go into the inventory. The
upgrade cannot be taken out while the grid holds items. The `craft` program keeps a pattern in the grid and refills it
from the inventory. Players reach the same grid on the "Crafting" page of the turtle's screen, which shows the result
as a crafting table does.

## absorbUntil {#absorbUntil}

Takes energy from the block on a side until an amount of FE arrived or nothing moves any more (the source is empty,
the turtle full, the rate 0), so it never waits forever. Gives the energy taken.

## transferUntil {#transferUntil}

Gives energy to the block on a side until an amount of FE arrived or nothing moves any more. Gives the energy moved.

## chargeToFull {#chargeToFull}

Fills the turtle's energy from the block on a side, as far as it gives. Gives the energy taken.

## drainEmpty {#drainEmpty}

Empties the turtle's energy into the block on a side, as far as it takes. Gives the energy moved.

## forward {#forward}

Moves the turtle one block forward. Fails with `ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, `ERR_TURTLE_WORLD_LIMIT`
or `ERR_TURTLE_PROTECTED` when it cannot move there.

## back {#back}

Moves the turtle one block back, without turning. Fails as `forward` does.

## up {#up}

Moves the turtle one block up. Fails as `forward` does.

## down {#down}

Moves the turtle one block down. Fails as `forward` does.

## turnLeft {#turnLeft}

Turns the turtle 90 degrees to the left. Free of fuel.

## turnRight {#turnRight}

Turns the turtle 90 degrees to the right. Free of fuel.

## getFacing {#getFacing}

The direction the turtle faces: north, south, east or west, as a vector of length 1 (east is +x, south is +z, so north
is z = -1). GPS says where a turtle is, this which way it looks. Needs a compass or a wireless modem as a module;
fails with `ERR_NO_COMPASS` otherwise.

## dig {#dig}

Breaks the block in front with the item in a hand (by default the one that digs it fastest and keeps its drops; see
Hands), taking the time a player would (see Digging takes time). True when a block was broken, false when there is
none (or only a fluid). Fails with `ERR_TURTLE_TOOL` (the item does not harvest the block, and the dig is not
forced), `ERR_TURTLE_UNBREAKABLE`, `ERR_TURTLE_PROTECTED`, `ERR_TURTLE_INTERRUPTED` or `ERR_TURTLE_NO_HANDS`.

## digUp {#digUp}

Breaks the block above, as `dig` does.

## digDown {#digDown}

Breaks the block below, as `dig` does.

## use {#use}

Right-clicks in front with the item in a hand (by default the right one, then the left), as a player does: on an
entity, on a block, into the empty space in front or into the air (see Hands). Downwards, a hoe or shovel also reaches
the block below an empty one. True when something was used, false when nothing happened. Fails with `ERR_TURTLE_TOOL`
(food or drink), `ERR_TURTLE_PROTECTED` or `ERR_TURTLE_NO_HANDS`.

## useUp {#useUp}

Right-clicks upwards, as `use` does.

## useDown {#useDown}

Right-clicks downwards, as `use` does.

## drop {#drop}

Puts items of the selected slot (all of them, or a number up to 64) into the inventory in front, or onto the ground
when there is none. Gives the number of items moved, 0 for an empty slot. Fails with `ERR_TURTLE_NO_SPACE` when the
inventory is full.

## dropUp {#dropUp}

Drops upwards, as `drop` does.

## dropDown {#dropDown}

Drops downwards, as `drop` does.

## select {#select}

Selects one of the inventory's slots: the slot that placing, dropping, refuelling and the other item actions use.

## getItemCount {#getItemCount}

The number of items in a slot (by default the selected one).

## getItemSpace {#getItemSpace}

How many more items fit into a slot (by default the selected one): 51 for a slot with 13 dirt.

## detect {#detect}

Whether there is a block in front: anything but air or a fluid.

## detectUp {#detectUp}

Whether there is a block above.

## detectDown {#detectDown}

Whether there is a block below.

## compare {#compare}

Whether the block in front is the block of the item in the selected slot.

## compareUp {#compareUp}

Whether the block above is the block of the item in the selected slot.

## compareDown {#compareDown}

Whether the block below is the block of the item in the selected slot.

## attack {#attack}

Attacks the entity in front with the item in a hand (by default the right one, or the left when only it holds
something), as a player's left click: with the item's attack damage and enchantments. True when an entity was
attacked, false when there is none. Fails with `ERR_TURTLE_NO_HANDS`.

## attackUp {#attackUp}

Attacks the entity above, as `attack` does.

## attackDown {#attackDown}

Attacks the entity below, as `attack` does.

## suck {#suck}

Takes items (a stack, or a number up to 64) from the inventory in front, or picks up items lying there, into the first
slot with room, starting at the selected one. Gives the number of items taken, 0 when there are none. Fails with
`ERR_TURTLE_NO_SPACE` when the turtle has no room.

## suckUp {#suckUp}

Takes items from above, as `suck` does.

## suckDown {#suckDown}

Takes items from below, as `suck` does.

## getEnergy {#getEnergy}

The energy the turtle holds, in FE, with that of its battery modules.

## isEnergyNeeded {#isEnergyNeeded}

Whether moving costs energy. False when the server lets turtles move without fuel: then only moving is free (see Fuel
and energy).

## burn {#burn}

Lights one item in the burner and gives the energy it will give, which comes in over time at the burn rate. What the
item leaves (an empty bucket) stays in the burner. Fails with `ERR_TURTLE_NOT_FUEL` when the burner is empty or holds
no fuel, and with `ERR_TURTLE_BUSY` while a flame burns or a tank feeds the burner.

## fillBurner {#fillBurner}

Moves items (all, or a number) from the selected slot into the burner and gives the number moved, 0 for an empty slot.
A count of 0 only checks the items. Fails with `ERR_TURTLE_NOT_FUEL` for items that neither burn nor hold energy, and
with `ERR_TURTLE_NO_SPACE` when the burner holds another item or is full.

## emptyBurner {#emptyBurner}

Moves items (all, or a number) from the burner into the selected slot and gives the number moved, 0 for an empty
burner. Fails with `ERR_TURTLE_NO_SPACE` when the selected slot holds another item or is full.

## getBurner {#getBurner}

What the burner holds and does, as a [`BurnerState`](#BurnerState).

## setBurnerMode {#setBurnerMode}

What happens to an item holding energy in the burner: `"charge"` charges it from the turtle, `"discharge"` charges the
turtle from it, at most at the turtle's charge and discharge rates per tick, and `"off"` (the start) leaves it alone.

## compareTo {#compareTo}

Whether the selected slot holds the same item as another slot.

## transferTo {#transferTo}

Moves items (all, or a number) from the selected slot into another slot. Gives the number moved, 0 for an empty slot.
Fails with `ERR_TURTLE_NO_SPACE` when the other slot has no room.

## getInventorySize {#getInventorySize}

The number of slots in the turtle's inventory: 9 on a normal turtle (3 × 3), 16 on an advanced one (4 × 4), 25 on a
netherite one (5 × 5). Slots
count from 0 to one less (from 1 in Lua); a slot past the end fails as an argument out of range that names the real
range.

## getSelectedSlot {#getSelectedSlot}

The selected slot, from 0 to `getInventorySize() - 1` (from 1 in Lua).

## getEnergyCapacity {#getEnergyCapacity}

The most energy the turtle can hold, in FE: by default 400,000 for a turtle and 2,000,000 for an advanced one (server
options `normal_energy_capacity` and `advanced_energy_capacity`), changed by its [upgrades](../reference/upgrades.md),
plus the capacity of its battery modules.

## getEnergyPerMovement {#getEnergyPerMovement}

The energy one move costs, in FE (20 by default, server options `normal_energy_per_move` and
`advanced_energy_per_move`, changed by the turtle's [upgrades](../reference/upgrades.md)). The energy held divided by
it is the number of moves left.

## setChargeRate {#setChargeRate}

Sets how much energy per tick the turtle takes in on a side (front, back, left, right, top, bottom) when a block next
to it charges it; 0 stops charging there. Capped by the server's maximum. A new turtle takes in as much as the
server's maximum allows on every side (server option `default_charge_rate`).

## getChargeRate {#getChargeRate}

How much energy per tick the turtle takes in on a side.

## setDischargeRate {#setDischargeRate}

Sets how much energy per tick the turtle gives out on a side when a block next to it draws from it; 0 stops it.
Capped by the server's maximum. A new turtle gives out nothing (server option `default_discharge_rate`).

## getDischargeRate {#getDischargeRate}

How much energy per tick the turtle gives out on a side.

## getMaxChargeRate {#getMaxChargeRate}

This turtle's maximum charge rate, in FE per tick, from the server's options per kind of turtle (`normal_max_charge_rate`, 2,000 by default; `advanced_max_charge_rate`, 10,000): the fastest it can be charged, about 10 seconds from empty to full, plus the rates of its equipped batteries. A battery's rate is what its item shows: one that takes all it has room for shows none and counts with the turtle's own rate. It caps each side (with the side's own charge rate) and each `absorbEnergy` call; the turtle as an item in a charger takes the same.

## getMaxDischargeRate {#getMaxDischargeRate}

This turtle's maximum discharge rate, in FE per tick, from the server's options per kind of turtle (`normal_max_discharge_rate`, 2,000 by default; `advanced_max_discharge_rate`, 10,000). Equipped batteries add their rates, as for [the charge rate](#getMaxChargeRate). It caps each side (with the side's own discharge rate) and each `transferEnergy` call; the turtle as an item gives the same.

## transferEnergy {#transferEnergy}

Gives energy, once, to the block on a side: at most the given amount, the energy held, the server's maximum discharge
rate and what the block takes. Gives the energy moved. The side's discharge rate does not apply.

## absorbEnergy {#absorbEnergy}

Takes energy, once, from the block on a side: at most the given amount, the room left, the server's maximum charge
rate and what the block gives. Gives the energy moved. The side's charge rate does not apply.

## equipModule {#equipModule}

Plugs the item in the selected slot in as a module, into a module slot (by default the first free one); one item of a
stack goes, and a module already in that slot comes out into the inventory. Gives the module's device name. Fails with
`ERR_TURTLE_NOT_MODULE` when no item is selected or it is no module, and with `ERR_TURTLE_NO_SPACE` when the turtle has
no such slot or no free one.

## unequipModule {#unequipModule}

Takes a module out, by its device name or its module slot, into the selected slot (or the next one with room; dropped
when the inventory is full). Gives true once it came out, false when there is no such module.

## getModules {#getModules}

The turtle's modules, by slot; empty slots are left out.

## equip {#equip}

Puts the stack in the selected slot (or the given one) into a hand, as a player swaps an item into their hand: the
slot and the hand swap their stacks, so what the hand held comes out into that slot. Gives the details of the item
now in the hand, `null` when it is empty. Fails with `ERR_TURTLE_NO_HANDS` when the turtle has no hands and with
`ERR_TURTLE_CANNOT_HOLD` for an item that needs aiming (it stays in its slot).

## unequip {#unequip}

Takes the stack out of a hand into the selected slot (or the next one with room; dropped when the inventory is full).
Gives true once it came out, false when the hand was empty. Fails with `ERR_TURTLE_NO_HANDS`.

## getHand {#getHand}

The [details](../reference/item-details.md) of the item in a hand, with its wear for a tool, or `null` for an empty
hand or a turtle without hands.

## hasHands {#hasHands}

Whether the turtle has hands: whether one of its upgrades is the mechanical hand. Only a player or another computer
changes the upgrades.

## hasCrafting {#hasCrafting}

Whether the turtle has a crafting grid: whether one of its upgrades is the crafting upgrade (a crafting table).

## getGrid {#getGrid}

What the crafting grid holds: the [basic details](../reference/item-details.md) of the items by grid slot, empty slots
left out, or `null` when the turtle has no crafting grid.

## toGrid {#toGrid}

Moves items from the selected slot into a grid slot, at most `count` (all by default), where they stack with the same
item. Gives the number of items moved, 0 when the selected slot is empty. Fails with `ERR_TURTLE_NO_CRAFTING` without
a crafting grid and with `ERR_TURTLE_NO_SPACE` when the grid slot holds another item or is full.

## fromGrid {#fromGrid}

Moves items from a grid slot into the selected slot (or the next ones with room), at most `count`. Gives the number of
items moved, 0 when the grid slot is empty. Fails with `ERR_TURTLE_NO_CRAFTING` and, when the inventory is full, with
`ERR_TURTLE_NO_SPACE`.

## clearGrid {#clearGrid}

Moves everything in the crafting grid into the inventory, from the selected slot on. Gives the number of items moved,
0 when the grid is empty. Fails with `ERR_TURTLE_NO_CRAFTING` and, when items stay in the grid for lack of room, with
`ERR_TURTLE_NO_SPACE`.

## craft {#craft}

Crafts with the items in the crafting grid, at most `count` times (64 by default; 0 only checks that a recipe
matches). Every craft uses one item of each filled grid slot; what a recipe leaves stays in the grid. The results go
into the selected slot or the next ones with room, and are dropped when the inventory is full. Gives true once
crafted. Fails with `ERR_TURTLE_NO_CRAFTING` and, when no recipe matches the grid, with `ERR_TURTLE_NO_RECIPE`.

## isMiningTool {#isMiningTool}

Whether the item in a hand, or in a slot, digs what a pickaxe digs: a pickaxe, a tool in `c:tools/mining_tool`, or
another tool that harvests stone (another mod's drill). Digging programs look for it in the hands and the inventory.

## isTool {#isTool}

Whether the item in a hand, or in a slot, is a tool (a pickaxe, a sword, shears, another mod's drill) rather than
another item. An energy tool charges itself from the turtle; a battery module is part of the turtle's energy.

## inspect {#inspect}

The block in front, described as [block details](../reference/block-details.md) (its name, state and tags), or
nothing when there is none.

## inspectUp {#inspectUp}

The block above, as `inspect` describes it.

## inspectDown {#inspectDown}

The block below, as `inspect` describes it.

## inspectEntity {#inspectEntity}

The entity in front, the one `attack` would hit, with its name, health and tags (as
[`commands.getEntities`](./commands.md#getEntities) gives them), or nothing when there is none. Players are passed
over. `inspect` reports the block there.

## inspectEntityUp {#inspectEntityUp}

The entity above, as `inspectEntity` describes it.

## inspectEntityDown {#inspectEntityDown}

The entity below, as `inspectEntity` describes it.

## getItemDetail {#getItemDetail}

The items in a slot (by default the selected one), described as [item details](../reference/item-details.md), or
nothing for an empty slot. It returns at once with everything but the components, the tooltip and the fields other
mods add; the detailed description adds those and waits for the next server tick.

## BurnerState {#BurnerState}

The turtle's burner, as `getBurner` gives it.

- `item` (item details or null): the items in the burner, as the basic [item details](../reference/item-details.md).
- `burning` (boolean): whether a flame burns.
- `fuel` (string or null): what burns, an item or fluid id (`"minecraft:coal"`, `"minecraft:lava"`).
- `ticksLeft` (number): the ticks until the flame is out at the burn rate.
- `energyLeft` (number): the energy still to come in, in FE.
- `rate` (number): the burn rate, in FE per tick.
- `mode` (string): `"charge"`, `"discharge"` or `"off"` (see `setBurnerMode`).
- `source` (string or null): where the fuel came from: `"burner"`, or the device name of the tank module.
- `feeding` (boolean): whether a tank feeds the burner.

## DirectionVector {#DirectionVector}

A direction in the world, as a vector of length 1: east is +x, up +y, south +z (north is z = -1).

- `x` (number): along west to east.
- `y` (number): along down to up.
- `z` (number): along north to south.

## DigOptions {#DigOptions}

How `dig` digs.

- `force` (boolean, optional): break whatever a player could break by hand, even with an item that does not harvest
  the block (its drops are then lost, as for a player).

## UseOptions {#UseOptions}

How `use` uses the item in a hand.

- `sneak` (boolean, optional): click while sneaking: the block's own interaction is skipped, so the item is used on it
  instead (a block is placed against a chest rather than opening it).
- `ticks` (number, optional): how long to hold the item in use, from 1 to 200 ticks. If not given, as long as the item
  needs: a brush brushes until the block is done, a shield, spyglass or goat horn is held for 1 tick, anything else
  for its use time. The call returns when the turtle lets go.
- `text` (string, optional): when the use places a sign, write this on its front, as a player would: lines split at a
  line break, at most four of 15 characters; one or two lines are centred.
- `look` (direction, optional): use the item as if the turtle looked this way, as a player looking in that direction:
  any vector but the zero vector (north-east is x = 1, z = -1). The block decides what that means: a furnace faces back
  at the turtle, stairs face away, a standing sign turns in 16 steps. The block clicked stays the one in front (or
  above, below). Where the turtle looks if not given.

## ItemEnergy {#ItemEnergy}

The energy an item holds, in [item details](../reference/item-details.md).

- `stored` (number): the energy stored, in FE.
- `capacity` (number): the most energy it can hold, in FE.

## ModuleInfo {#ModuleInfo}

A module of the turtle, as `getModules` gives it.

- `slot` (number): the module slot (from 0, from 1 in Lua).
- `name` (string or null): the module's device name; null for a module without a device (a crafting table).
- `item` (item details): the module's item, as the [item details](../reference/item-details.md).

## ItemHolds {#ItemHolds}

What an item holds, in [item details](../reference/item-details.md): as a turtle's module, it is the `inventory`,
`fluid_storage` or `energy_storage` device.

- `items` (boolean): whether it holds items (a shulker box, another mod's backpack).
- `fluids` (boolean): whether it holds fluids (a bucket, a tank).
- `energy` (boolean): whether it holds energy (a battery, an energy tool).

## ItemBlock {#ItemBlock}

The block an item places, in [item details](../reference/item-details.md).

- `name` (string): the block's id, which may differ from the item's (`minecraft:redstone_wire` for redstone dust).
- `falls` (boolean): whether the block falls when nothing holds it up (sand, gravel, concrete powder, anvils).

## ItemGroup {#ItemGroup}

A creative tab an item appears on, in [item details](../reference/item-details.md).

- `id` (string or null): the tab's id, if it has one.
- `displayName` (string): the tab's name.

## ItemEnchantment {#ItemEnchantment}

An enchantment of an item, in [item details](../reference/item-details.md).

- `name` (string): the enchantment's id.
- `level` (number): its level.
- `displayName` (string): its name and level, as the tooltip shows them.

## ItemPotionEffect {#ItemPotionEffect}

An effect of a potion, tipped arrow or similar, in [item details](../reference/item-details.md).

- `name` (string): the effect's id.
- `displayName` (string): its name, as the tooltip shows it.
- `potency` (number or null): its potency (II, III, …) if above I.
- `duration` (number or null): its duration in seconds (`Infinity` for an endless effect); `null` for an instant one.

## ItemAttribute {#ItemAttribute}

An attribute modifier of an item (`+7 Attack Damage` in its tooltip), in [item details](../reference/item-details.md).

- `attribute` (string): the attribute's id.
- `displayName` (string): the attribute's name.
- `id` (string): the modifier's id.
- `amount` (number): the amount the modifier adds or multiplies.
- `operation` (string): how the amount applies (`add_value`, `add_multiplied_base`, …).
- `slot` (string): where the item must be for the modifier to apply (`mainhand`, `any`, …).
