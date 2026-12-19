---
module: devices/turtle
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

Another turtle next to this computer or turtle (or behind a wired modem), seen as a device. It is a
[computer](./computer.md) as well, and its slots (9 or 16, by its tier) are an [inventory](./inventory.md). Besides that it reaches the parts
of the turtle that hoppers and pipes never see: its upgrade slots, its module slots, its [hands](../turtle.md#equip) and
its burner and its [crafting grid](../turtle.md#craft). Their functions move items to and from another inventory device, as `pushItems` and `pullItems` do; only
what fits goes in: an upgrade for turtles or a [module](../turtle.md#equipModule), one per slot, a stack of anything a
hand can hold into a hand, any item into a grid slot that is empty or holds the same item, and fuel or an item that holds energy into the burner. Slots count from 0 (from 1 in Lua).

A turtle never changes its own upgrades, modules or burner this way: those functions fail with `EPERM` when the turtle
itself calls them. Its hands it may fill and empty, as it does with [`turtle.equip`](../turtle.md#equip) anyway. An
upgrade whose module slots still hold modules, or whose hands hold items, stays in (`ERR_TURTLE_SLOTS_IN_USE`). A
target or source that does not exist or is no inventory, and a slot out of range, fail too.

## getUpgrades {#getUpgrades}

The turtle's upgrade slots and the upgrades in them.

## getModules {#getModules}

The turtle's module slots and the modules in them.

## getHands {#getHands}

What the turtle's hands hold, `{ left, right }`, each the [item details](../../reference/item-details.md) (with a tool's
wear) or `null` for an empty hand, as the turtle's own [`turtle.getHand`](../turtle.md#getHand) reports them. `null`
when the turtle has no hands.

## getBurner {#getBurner}

What the turtle's burner holds and does, as the turtle's own [`turtle.getBurner()`](../turtle.md#getBurner) reports it.

## getGrid {#getGrid}

What the turtle's crafting grid holds, its nine slots row by row, as [`turtle.getGrid`](../turtle.md#getGrid) lists
them; `null` when the turtle has no crafting grid.

## pushUpgrade {#pushUpgrade}

Moves the upgrade in an upgrade slot into another inventory, into a slot of it or wherever it fits. Gives 1, or 0 when
the slot is empty or the inventory has no room. Fails with `ERR_TURTLE_SLOTS_IN_USE` while module slots the upgrade
adds hold modules.

## pullUpgrade {#pullUpgrade}

Moves an upgrade for turtles from a slot of another inventory into an upgrade slot, by default the first free one.
Gives 1, or 0 when there is nothing, it is no upgrade for turtles or no slot is free.

## pushModule {#pushModule}

Moves the module in a module slot into another inventory, into a slot of it or wherever it fits. Gives 1, or 0 when
the slot is empty or the inventory has no room.

## pullModule {#pullModule}

Moves a module from a slot of another inventory into a module slot, by default the first free one. Gives 1, or 0 when
there is nothing, it is no module or no slot is free.

## pushHand {#pushHand}

Moves the items in one of the turtle's hands into another inventory: at most a limit (by default all), into a slot of it
or wherever they fit. Gives the number moved, 0 when the hand is empty or the inventory has no room. Fails with
`ERR_TURTLE_NO_HANDS` when the turtle has no hands.

## pullHand {#pullHand}

Moves items from a slot of another inventory into one of the turtle's hands, at most a limit (by default as many as fit).
A hand holds a stack of anything but items that need aiming (a bow, a crossbow, a trident, anything thrown):
`ERR_TURTLE_CANNOT_HOLD`. Gives the number moved, 0 when there is nothing or the hand holds another item. Fails with
`ERR_TURTLE_NO_HANDS` when the turtle has no hands.

## pushGrid {#pushGrid}

Moves the items in a slot of the turtle's crafting grid into another inventory: at most a limit (by default all), into
a slot of it or wherever they fit. Gives the number moved. Fails with `ERR_TURTLE_NO_CRAFTING` when the turtle has no
crafting grid. The turtle may call it itself.

## pullGrid {#pullGrid}

Moves items from a slot of another inventory into a slot of the turtle's crafting grid, at most a limit (by default as
many as fit). Gives the number moved, 0 when there is nothing or the grid slot holds another item. Fails with
`ERR_TURTLE_NO_CRAFTING` when the turtle has no crafting grid. The turtle may call it itself.

## pushBurner {#pushBurner}

Moves the items in the burner into another inventory: at most a limit (by default all), into a slot of it or wherever
they fit. Gives the number moved.

## pullBurner {#pullBurner}

Moves fuel or an item that holds energy from a slot of another inventory into the burner, at most a limit. Gives the
number moved, 0 when the item does not burn or the burner holds something else.

## turnOn {#turnOn}

Turns the turtle on.

## shutdown {#shutdown}

Shuts the turtle down.

## reboot {#reboot}

Reboots the turtle, or turns it on.

## getID {#getID}

The turtle's computer id.

## isOn {#isOn}

Whether the turtle is on.

## getLabel {#getLabel}

The turtle's label, or nothing.

## HandItems {#HandItems}

What the turtle's hands hold, as `getHands` gives it.

- `left` (item details or `null`): the item in the left hand.
- `right` (item details or `null`): the item in the right hand, the main hand.

## TurtleSlots {#TurtleSlots}

Some of the turtle's slots, as `getUpgrades`, `getModules` and `getGrid` give them.

- `size` (number): how many slots there are.
- `items` (map of slot to item details): what is in them, by slot (only the slots that hold something), as the basic
  [item details](../../reference/item-details.md).
