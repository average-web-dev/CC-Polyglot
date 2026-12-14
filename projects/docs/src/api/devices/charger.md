---
module: devices/charger
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# charger

A charger in a slot of a pocket computer (its item is a lightning rod for now). It charges the items of the player
carrying the pocket computer, or takes energy from them. It stores no energy itself: it draws on an energy item (a
battery) equipped in the pocket computer's other slot, as a [`pocket_equipment`](./pocket_equipment.md), and fails with
`ERR_NO_ENERGY` without one.

Slots are the player's inventory: 0–8 the hotbar, 9–35 the rest, 36–39 the armour (feet to head) and 40 the offhand
(from 1 in Lua), as in the [`player`](../player.md) module. Only the player carrying the pocket computer counts (`ERR_POCKET_NO_PLAYER` when none does), and only
while the server's `pocket.player_access` is not `off` (`EPERM` otherwise). The pocket computer itself is never
charged from itself.

## chargePlayerItem {#chargePlayerItem}

Moves energy from the pocket computer's energy item into an item of the player, at most `limit`. Gives the energy
moved: 0 when nothing moved (an empty slot, an item that holds no energy or is full, an empty energy item, the pocket
computer itself).

## dischargePlayerItem {#dischargePlayerItem}

Moves energy from an item of the player into the pocket computer's energy item, at most `limit`. Gives the energy
moved, 0 when nothing moved.

## setAutoCharge {#setAutoCharge}

Charges the items in the player's hands every tick, as much as they and the energy item allow. Off until switched on,
and off again when the charger is unequipped or the computer restarts.

## isAutoCharge {#isAutoCharge}

Whether the items in the player's hands are charged every tick.
