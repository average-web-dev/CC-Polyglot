---
module: pocket
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

A pocket computer's upgrades, which way it faces, what its player looks at and its action keys; the module exists only
on pocket computers.

A pocket computer has two upgrade slots, `top` and `bottom`, each with its device on that side of the computer
(`peripheral.wrap('top')`). The bottom slot is temporary: upgrade slots will be reworked (#97). Crafting an upgrade onto
a pocket computer fills the top slot, or the bottom one when the top is taken.

Equipping and unequipping fail with `ERR_POCKET_NO_PLAYER` when no player holds the pocket computer. Which way it faces
is the way its holder looks: the nearest of north, south, east and west as a vector (as a turtle has it), and the exact
yaw and pitch in degrees as the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90 is
up). That needs a compass or a wireless modem in one of the slots (`ERR_NO_COMPASS` otherwise). A compass (or recovery
compass) is also a [`compass` device](./devices/compass.md), which tells where its needle points.

What the player carrying the pocket computer looks at is its target: the block or entity under their crosshair, within
their reach, as they see it (other players are looked through). `inspect()` describes it; an equipped tank pumps and
pours there. The target has no coordinates, only the side of the block and the distance from the player's eyes.

Any item that holds items, fluids or energy (a shulker box, a tank, a battery) can be equipped too, one taken from a
stack; it keeps what it holds and is a [`pocket_equipment` device](./devices/pocket_equipment.md). Turtles and pocket
computers cannot. The [charger](./devices/charger.md) (a lightning rod for now) charges the player's items from an
energy item in the other slot.

The game's controls have four action keys, "Pocket Action 1" to "4" (unbound until the player binds them). A process
takes one with a label; when the player holding the pocket computer presses it, the computer gets a
[`pocket_action`](./events-native.md#pocket_action) event. A registration ends with its process or a reboot. A process
may hold an action as a fallback, which gives way to a normal registration and has the key again once that one is gone:
a program can take a key that a service offers meanwhile.

## equip {#equip}

Puts the first other upgrade from the player's inventory into a slot (`top` if left out), and the old one into the
inventory. Fails with `ERR_POCKET_UPGRADE` when the player carries no upgrade the pocket computer can use.

## unequip {#unequip}

Takes the upgrade in a slot (`top` if left out) off, into the player's inventory. False when there was none.

## getEnergy {#getEnergy}

The energy the pocket computer carries, in FE: the sum of its batteries, the items with energy equipped in its slots.
Energy tools do not count, and a pocket computer has no store of its own, so it is `0` without a battery. A charger
charging the pocket computer shares the energy out over its batteries by capacity, and while it runs the pocket
computer evens out their fill ratios.

## getEnergyCapacity {#getEnergyCapacity}

The most energy the pocket computer can carry: the summed capacity of its batteries, `0` without one.

## getFacing {#getFacing}

Which way the pocket computer faces: the way its holder looks, as a direction and as yaw and pitch.

## inspect {#inspect}

What the player carrying the pocket computer looks at: `kind` `block` with the side looked at (`face`) and its
[block details](../reference/block-details.md), or `entity` with the entity's details (as
[`commands.getEntities`](./commands.md#getEntities) gives them), and the `distance` from the player's eyes; nothing
when nothing is in reach. Works from anywhere in the player's inventory. Fails with `ERR_POCKET_NO_PLAYER` when no
player carries the pocket computer.

## registerAction {#registerAction}

Takes an action key, 1 to 4, for the calling process, with a label for the player; registering again changes the label
or the kind. Options: `fallback` (false by default) to give way to normal registrations. Fails with `EBUSY` when
another process holds the action the same way (normal or fallback).

## unregisterAction {#unregisterAction}

Gives up an action key the calling process holds. False when nobody held it; fails with `EPERM` when another process
does.

## getActions {#getActions}

The registrations of the action keys, by action, the normal one before the fallback.

## PocketActionOptions {#PocketActionOptions}

How an action key is registered.

- `fallback` (boolean, optional): give way to a normal registration of another process, and have the key again once it
  is gone. False if left out.

## PocketActionRegistration {#PocketActionRegistration}

A registration of an action key.

- `action` (number): the action key, 1 to 4.
- `label` (string): what the action does, for the player.
- `fallback` (boolean): whether it gives way to a normal registration.
- `pid` (number): the process holding it.
- `active` (boolean): whether a key press goes to it now (a fallback is not while a normal registration is there).

## PocketTargetDetail {#PocketTargetDetail}

What the player carrying a pocket computer looks at.

- `kind` (string): `block` or `entity`.
- `distance` (number): how far the point looked at is from the player's eyes, in blocks.
- `face` (string, optional): the side of the block looked at (`north`, `up`, …); only for a block.
- `block` (object, optional): the block's [details](../reference/block-details.md); only for a block.
- `entity` (object, optional): the entity's details; only for an entity.

## PocketFacing {#PocketFacing}

Which way a pocket computer faces: the way its holder (or the reader of the lectern it lies on) looks.

- `x` (number): the direction along west to east: -1, 0 or 1.
- `y` (number): always 0.
- `z` (number): the direction along north to south: -1, 0 or 1. Together with `x` one of the four directions, as a
  turtle's facing (north is `z` = -1).
- `yaw` (number): the exact horizontal angle in degrees: 0 south, 90 west, -90 east, -180 north.
- `pitch` (number): the exact vertical angle in degrees: -90 straight up, 90 straight down.
