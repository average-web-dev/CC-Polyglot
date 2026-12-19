---
module: pocket
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

A pocket computer's modules, which way it faces and its action keys; the module exists only on pocket computers. The
player carrying it, what they look at and acting as them are the [`player`](./player.md) module.

A pocket computer has two numbered module slots (more with an upgrade that adds some). A module is a device the
pocket computer plugs in itself: a wireless modem, a speaker, a compass, or any item that holds items, fluids or energy
(a shulker box, a tank, a battery; one taken from a stack, keeping what it holds, a
[`pocket_module` device](./devices/pocket_module.md)). Turtles and pocket computers are no modules. A module's device is
attached on no side: wrap it by its name (`getModules`). Crafting a module onto a pocket computer fills the first free
module slot.

Its upgrades are another matter: they change what the pocket computer can do, and only the player changes them, in the
pocket computer's screen or by crafting ([upgrades](../reference/upgrades.md)). The player upgrade lets the
[`player`](./player.md) module act on the player, the charger upgrade charges the player's items from the batteries
among the modules, and the crafting upgrade gives it a crafting grid ([`player.craft`](./player.md#craft)). A normal
pocket computer has one upgrade slot, an advanced one four and a netherite one eight; a netherite pocket computer is
smithed from an advanced one.

Plugging modules in and out fails with `ERR_POCKET_NO_PLAYER` when no player holds the pocket computer. Which way it
faces is the way its holder looks: the nearest of north, south, east and west as a vector (as a turtle has it), and the
exact yaw and pitch in degrees as the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90
is up). That needs a compass or a wireless modem among the modules (`ERR_NO_COMPASS` otherwise). A compass (or
recovery compass) is also a [`compass` device](./devices/compass.md), which tells where its needle points.

The game's controls have four action keys, "Pocket Action 1" to "4" (unbound until the player binds them). A process
takes one with a label; when the player holding the pocket computer presses it, the computer gets a
[`pocket_action`](./events-native.md#pocket_action) event. A registration ends with its process or a reboot. A process
may hold an action as a fallback, which gives way to a normal registration and has the key again once that one is gone:
a program can take a key that a service offers meanwhile.

## equipModule {#equipModule}

Plugs a module in from the player's inventory: the first item that is one, from the selected slot on, then the offhand.
It goes into a module slot (by default the first free one); one item of a stack goes, and a module already in that
slot comes out into the inventory. Gives the module's device name. Fails with `ERR_POCKET_NOT_MODULE` when the player
carries no module (other than the one in that slot), and with `ERR_POCKET_NO_SPACE` when the pocket computer has no
such slot or no free one.

## unequipModule {#unequipModule}

Takes a module out, by its device name or its module slot, into the player's inventory (dropped when it is full). Gives
true once it came out, false when there is no such module.

## getModules {#getModules}

The pocket computer's modules, by slot; empty slots are left out.

## getEnergy {#getEnergy}

The energy the pocket computer carries, in FE: the sum of its batteries, the modules that hold energy.
Energy tools do not count, and a pocket computer has no store of its own, so it is `0` without a battery. A charger
charging the pocket computer shares the energy out over its batteries by capacity, and while it runs the pocket
computer evens out their fill ratios.

## getEnergyCapacity {#getEnergyCapacity}

The most energy the pocket computer can carry: the summed capacity of its batteries, `0` without one.

## getFacing {#getFacing}

Which way the pocket computer faces: the way its holder looks, as a direction and as yaw and pitch.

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

## PocketModuleInfo {#PocketModuleInfo}

A module of the pocket computer, as `getModules` gives it.

- `slot` (number): the module slot (from 0, from 1 in Lua).
- `name` (string or null): the module's device name.
- `item` (item details): the module's item, as the [item details](../reference/item-details.md).

## PocketFacing {#PocketFacing}

Which way a pocket computer faces: the way its holder (or the reader of the lectern it lies on) looks.

- `x` (number): the direction along west to east: -1, 0 or 1.
- `y` (number): always 0.
- `z` (number): the direction along north to south: -1, 0 or 1. Together with `x` one of the four directions, as a
  turtle's facing (north is `z` = -1).
- `yaw` (number): the exact horizontal angle in degrees: 0 south, 90 west, -90 east, -180 north.
- `pitch` (number): the exact vertical angle in degrees: -90 straight up, 90 straight down.
