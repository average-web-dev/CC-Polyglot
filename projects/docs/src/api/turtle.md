---
module: turtle
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

<!-- seed -->
A turtle's body (only on turtles): `import turtle from 'turtle'`. Actions block until done.

An action has three outcomes. When there is nothing to do, it returns a value: `dig()`, `attack()`, `use()` and
`place()` return `false` (and `true` when they did something), `drop()`, `suck()` and `transferTo()` the number of
items moved (`0`), `inspect()` `null`. When the world refuses an action, it throws an `Error` whose `code` says why
and whose message is the reason ("Movement obstructed"):

| Code | Why |
|---|---|
| `ERR_TURTLE_OBSTRUCTED` | Something is in the way (a move, a block to place) |
| `ERR_TURTLE_NO_FUEL` | No fuel to move |
| `ERR_TURTLE_WORLD_LIMIT` | Too high or low, out of the loaded world, the world border |
| `ERR_TURTLE_PROTECTED` | A protected block or area |
| `ERR_TURTLE_UNBREAKABLE` | A block that cannot be broken (bedrock) |
| `ERR_TURTLE_TOOL` | No tool, or a tool or item that cannot do it |
| `ERR_TURTLE_NO_SPACE` | No room for the items |
| `ERR_TURTLE_NO_RECIPE` | No recipe (`craft`) |
| `ERR_TURTLE_NOT_FUEL` | Nothing to burn, or items that do not burn (`refuel`) |
| `ERR_TURTLE_UPGRADE` | The item is no upgrade (`equipLeft`, `equipRight`) |
| `ERR_TURTLE_INTERRUPTED` | A dig stopped: the turtle moved, the block or the tool changed |
| `ERR_TURTLE_BUSY` | More than 16 commands are waiting |

A program that does not catch the error stops with it. Catch only what the program can handle:

The native functions are listed under "Functions" below. What they leave unsaid:

- `dig()` only breaks blocks; `use()` is the tool's right click (a hoe tills, a shovel makes a path, an axe strips a
  log).
- An equipped item that holds items, fluids or energy (a shulker box, a tank, a battery) is a `turtle_equipment`
  device (see `man peripheral`).
- `getFacing()` needs a compass or a wireless modem equipped and throws an error with code `ERR_NO_COMPASS`
  otherwise.
- The module adds the energy helpers `absorbUntil`, `transferUntil`, `chargeToFull` and `drainEmpty`.

`isEnergyNeeded()` is false when the server lets turtles move without fuel (`need_fuel = false`). Only moving is free
then: the energy a turtle stores, refuels and exchanges with other blocks works as with fuel.

`refuel` burns items as a furnace does, one at a time, so other mods' fuels work: what an item leaves (an empty
bucket, or the item itself for a fuel that is not used up) goes back into its slot.

`require('turtle/promises')` returns promises instead of blocking; a failure rejects the promise.

### Tools

Every vanilla pickaxe, axe, shovel, hoe and sword (wooden to netherite) and shears can be equipped, enchanted or
not. A tool of too low a tier does not dig what it could not harvest (an iron pickaxe and obsidian: "Cannot break
block with this tool"), and neither does a tool that is wrong for the block (an axe and stone). Shears harvest leaves,
cobwebs, vines, grass and wool as themselves, and attacking with them shears a sheep, a mooshroom, a snow golem or a
bogged instead of hurting it.

Other tools are equipped too: any item with the `minecraft:tool` component or in the `c:tools` tag, such as another
mod's drill or the mace (not those in the item tag `cc_polyglot:turtle_tool_excluded`). Such a turtle is named after
its tool ("Mace Turtle"; "Tooled Turtle" for a long name). It digs, attacks and uses like the built-in tools; `use()`
right-clicks the block in front with it (to switch a tool's mode, sneak with the mechanical hand instead). A tool
that holds energy is charged from the turtle's energy before every dig, attack and use and on every tick of a dig, up
to its capacity or `tool_charge` FE in the `turtle` section of `cc_polyglot-server.toml` (10 000 by default; 0 never
charges), whichever is less; every FE is taken from the turtle, also on servers where turtles need no fuel.

`isMiningTool(side)` tells whether the tool on a side digs what a pickaxe digs: a pickaxe, a tool in
`c:tools/mining_tool`, or one that harvests stone; `isMiningTool(slot)` asks the same of the item in an inventory slot
(1–16). `excavate` and `stripmine` find their tool with it.

Bows, crossbows, tridents, fishing rods and shields (and what other mods put in their `c:tools` sub-tags) are not
equipped as tools, as a turtle neither aims nor blocks. Such an item that holds items, fluids or energy is equipped as
equipment instead.

Enchantments work as in a player's hand: Silk Touch, Fortune, Looting, Sharpness, Smite, Bane of Arthropods, Fire
Aspect, Knockback, Unbreaking and Mending. Mending repairs the tool with the experience its digging or attacking
drops; what it does not need stays in the world. Sweeping Edge and curses have no effect.

### Digging takes time

A turtle breaks a block as a player would with the same tool, but 4/3 as fast (in 3/4 of the player's time): a diamond
pickaxe breaks stone in 5 ticks, deepslate in 9 and obsidian in 141, a wooden pickaxe stone in 17. Efficiency makes it
faster; Haste and being under water do not matter. Players see the block crack meanwhile. `dig()` returns once the block is broken; it fails with "The block changed" when something
else breaks or replaces the block, and "The item changed" when the tool is unequipped in between. A program that ends
(or is killed) stops its dig at once, and the block heals. A server sets the pace with `dig_speed` in the `turtle`
section of `cc_polyglot-server.toml` (percent; 0 breaks every block at once).

### Mechanical hand

The mechanical hand (iron ingots around a piston, a lever below; "Handy Turtle") acts with the item in the selected
slot, as a player's hand does. Pair it with a tool on the other side, and pass the side when both could act
(`turtle.use('left')`).

- `use(side?, options?)` is a right click: on an entity in front first (shear a sheep, milk a cow, saddle a pig), then
  on the block in front, or the one behind it when the space in front is empty (press a button, flip a lever, open a
  door, place a block against it, fill a bucket from water, brush suspicious sand), then into the air. An empty hand
  uses the block itself. What the item leaves (a filled or empty bucket) goes back into the
  selected slot, else into the inventory, else onto the ground.
- `options.sneak` clicks while sneaking: the block's own interaction is skipped, so the item is used on it (place a
  block against a chest instead of opening it).
- `options.ticks` (1 to 200) is how long the item is held in use, in real ticks; the call returns when the hand lets
  go. The default is what the item needs: a brush brushes until the block is done, a shield, spyglass or goat horn is
  held for 1 tick, anything else for its use time. The inventory stays as it is meanwhile.
- `dig()` breaks the block in front with the item, as a left click does and as long as it takes (see "Digging takes
  time"), but only when the item harvests it: dirt with an empty hand, stone with a pickaxe ("Cannot break block with
  this item" otherwise). `dig(side, { force: true })` breaks anything a player could break by hand, without its drops
  when the item does not harvest it (stone with an empty hand); only the hand digs by force. `attack()` hits with the
  item's attack damage. Fortune, Silk Touch, Looting and the other enchantments of the item work.
- The item wears as in a player's hand, always: `tool_durability` is about equipped tools only.
- The hand refuses items one aims with ("Cannot aim with this item": bows, crossbows, tridents, anything thrown or
  shot, and the item tag `cc_polyglot:turtle_hand_cannot_use`, which holds ender pearls and fishing rods), does not
  eat or drink ("Cannot eat or drink"), does not use beds or respawn anchors (the block tag
  `cc_polyglot:turtle_hand_cannot_use`; "Cannot use this block"), and a block that opens a screen (a chest, a
  furnace) does nothing.

### Tool durability

By default plain tools never wear out, enchanted ones do. A server can change that with `tool_durability` in the
`[turtle]` section of `cc_polyglot-server.toml` (`never`, `when_enchanted` (the default), `always`); a tool upgrade
defined by a datapack may set its own `consumeDurability`. A tool that wears loses durability on digging and attacking
as in a player's hand, `getEquippedLeft()` / `getEquippedRight()` report `damage` and `maxDamage`, and a tool that
breaks is removed from the turtle and queues `turtle_tool_broken` with the side (`'left'` / `'right'`) and the tool's
item id:

## absorbUntil {#absorbUntil}

<!-- seed -->
Pull energy from the block on `side` until `amount` FE arrived or nothing moves any more (source dry, turtle
full, rate 0), so it never hangs. Returns the energy absorbed.

## transferUntil {#transferUntil}

<!-- seed -->
Push energy into the block on `side` until `amount` FE arrived or nothing moves any more. Returns the energy moved.

## chargeToFull {#chargeToFull}

<!-- seed -->
Fill the turtle's energy store from the block on `side`; returns the energy absorbed.

## drainEmpty {#drainEmpty}

<!-- seed -->
Empty the turtle's energy store into the block on `side`; returns the energy transferred.

## forward {#forward}

<!-- seed -->
Move the turtle forward one block.

## back {#back}

<!-- seed -->
Move the turtle backwards one block.

## up {#up}

<!-- seed -->
Move the turtle up one block.

## down {#down}

<!-- seed -->
Move the turtle down one block.

## turnLeft {#turnLeft}

<!-- seed -->
Rotate the turtle 90 degrees to the left.

## turnRight {#turnRight}

<!-- seed -->
Rotate the turtle 90 degrees to the right.

## getFacing {#getFacing}

<!-- seed -->
The direction the turtle faces in the world: north, south, east or west, as a vector ({ x: 0, y: 0, z: -1 } is north).

## dig {#dig}

<!-- seed -->
Attempt to break the block in front of the turtle.

## digUp {#digUp}

<!-- seed -->
Attempt to break the block above the turtle.

## digDown {#digDown}

<!-- seed -->
Attempt to break the block below the turtle.

## use {#use}

<!-- seed -->
Right-click the block in front of the turtle, as a player does.

## useUp {#useUp}

<!-- seed -->
Right-click the block above the turtle.

## useDown {#useDown}

<!-- seed -->
Right-click the block below the turtle.

## place {#place}

<!-- seed -->
Place a block or item into the world in front of the turtle.

## placeUp {#placeUp}

<!-- seed -->
Place a block or item into the world above the turtle.

## placeDown {#placeDown}

<!-- seed -->
Place a block or item into the world below the turtle.

## drop {#drop}

<!-- seed -->
Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if there is no inventory.

## dropUp {#dropUp}

<!-- seed -->
Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is no inventory.

## dropDown {#dropDown}

<!-- seed -->
Drop the currently selected stack into the inventory below the turtle, or as an item into the world if there is no inventory.

## select {#select}

<!-- seed -->
Change the currently selected slot.

## getItemCount {#getItemCount}

<!-- seed -->
Get the number of items in the given slot.

## getItemSpace {#getItemSpace}

<!-- seed -->
Get the remaining number of items which may be stored in this stack.

## detect {#detect}

<!-- seed -->
Check if there is a solid block in front of the turtle.

## detectUp {#detectUp}

<!-- seed -->
Check if there is a solid block above the turtle.

## detectDown {#detectDown}

<!-- seed -->
Check if there is a solid block below the turtle.

## compare {#compare}

<!-- seed -->
Check if the block in front of the turtle is equal to the item in the currently selected slot.

## compareUp {#compareUp}

<!-- seed -->
Check if the block above the turtle is equal to the item in the currently selected slot.

## compareDown {#compareDown}

<!-- seed -->
Check if the block below the turtle is equal to the item in the currently selected slot.

## attack {#attack}

<!-- seed -->
Attack the entity in front of the turtle.

## attackUp {#attackUp}

<!-- seed -->
Attack the entity above the turtle.

## attackDown {#attackDown}

<!-- seed -->
Attack the entity below the turtle.

## suck {#suck}

<!-- seed -->
Suck an item from the inventory in front of the turtle, or from an item floating in the world.

## suckUp {#suckUp}

<!-- seed -->
Suck an item from the inventory above the turtle, or from an item floating in the world.

## suckDown {#suckDown}

<!-- seed -->
Suck an item from the inventory below the turtle, or from an item floating in the world.

## getEnergy {#getEnergy}

<!-- seed -->
Get the amount of energy (Forge Energy) this turtle currently holds.

## isEnergyNeeded {#isEnergyNeeded}

<!-- seed -->
Determine whether this turtle consumes energy to move.

## refuel {#refuel}

<!-- seed -->
Refuel this turtle.

## compareTo {#compareTo}

<!-- seed -->
Compare the item in the currently selected slot to the item in another slot.

## transferTo {#transferTo}

<!-- seed -->
Move an item from the selected slot to another one.

## getSelectedSlot {#getSelectedSlot}

<!-- seed -->
Get the currently selected slot.

## getEnergyCapacity {#getEnergyCapacity}

<!-- seed -->
Get the maximum amount of energy (Forge Energy) this turtle can hold.

## getEnergyPerMovement {#getEnergyPerMovement}

<!-- seed -->
Get the amount of fuel (Forge Energy) a single movement consumes.

## setChargeRate {#setChargeRate}

<!-- seed -->
Set how much Forge Energy (FE/t) this turtle accepts from the given side when charged by an adjacent block.

## getChargeRate {#getChargeRate}

<!-- seed -->
Get how much Forge Energy (FE/t) this turtle accepts from the given side.

## setDischargeRate {#setDischargeRate}

<!-- seed -->
Set how much Forge Energy (FE/t) this turtle emits to the given side when discharged by an adjacent block.

## getDischargeRate {#getDischargeRate}

<!-- seed -->
Get how much Forge Energy (FE/t) this turtle emits to the given side.

## getMaxChargeRate {#getMaxChargeRate}

<!-- seed -->
Get the server-configured maximum charge rate (FE/t).

## getMaxDischargeRate {#getMaxDischargeRate}

<!-- seed -->
Get the server-configured maximum discharge rate (FE/t).

## transferEnergy {#transferEnergy}

<!-- seed -->
Push energy out of this turtle into the energy store of the block on the given side.

## absorbEnergy {#absorbEnergy}

<!-- seed -->
Pull energy from the energy store of the block on the given side into this turtle.

## equipLeft {#equipLeft}

<!-- seed -->
Equip (or unequip) an item on the left side of this turtle.

## equipRight {#equipRight}

<!-- seed -->
Equip (or unequip) an item on the right side of this turtle.

## getEquippedLeft {#getEquippedLeft}

<!-- seed -->
Get the upgrade currently equipped on the left of the turtle.

## getEquippedRight {#getEquippedRight}

<!-- seed -->
Get the upgrade currently equipped on the right of the turtle.

## isMiningTool {#isMiningTool}

<!-- seed -->
Whether the tool equipped on a side digs what a pickaxe digs: a pickaxe (minecraft:pickaxes), a mining tool (c:tools/mining_tool), or another tool that harvests stone (another mod's drill).
Whether the item in an inventory slot is a mining tool, as isMiningTool(side) would say once it is equipped.

## inspect {#inspect}

<!-- seed -->
Get information about the block in front of the turtle.

## inspectUp {#inspectUp}

<!-- seed -->
Get information about the block above the turtle.

## inspectDown {#inspectDown}

<!-- seed -->
Get information about the block below the turtle.

## getItemDetail {#getItemDetail}

<!-- seed -->
Get information about the items in the given slot.
