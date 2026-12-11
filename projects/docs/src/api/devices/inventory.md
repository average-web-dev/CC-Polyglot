---
module: devices/inventory
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# inventory

A block that holds items: a chest, a barrel, a furnace or a block of another mod, on NeoForge and Fabric alike.
Slots count from 0 (from 1 in Lua). Items move between this inventory and another device of the computer (next to it or behind a
wired modem), which is named by its id: a computer holds nothing itself, so it moves things between devices.

## size {#size}

The number of slots.

## list {#list}

The items in the inventory, by slot (only the slots that hold something): each item's name, count and a hash of its data that tells identical-looking items apart. `getItemDetail` gives more.

## getItemDetail {#getItemDetail}

The [details](../../reference/item-details.md) of the items in a slot, or nothing for an empty slot. Fails for a slot out of range.

## getItemLimit {#getItemLimit}

How many items a slot can hold: usually 64, hundreds or thousands in some inventories (barrels, caches). Fails for a slot out of range.

## moveItems {#moveItems}

Moves items from one slot of this inventory to another slot of it: at most a limit (by default a stack), into a slot or, without one, into the other slots that take them, stacks of the same item first and then empty slots. Gives the number of items moved. Fails when a slot is out of range.

## pushItems {#pushItems}

Moves items from a slot of this inventory to another inventory of the computer, named by its id: at most a limit (by default a stack), into a slot or wherever they fit. Gives the number of items moved. Fails when the other device is no inventory or a slot is out of range.

## pullItems {#pullItems}

Moves items from a slot of another inventory of the computer, named by its id, into this one: at most a limit, into a slot or wherever they fit. Gives the number of items moved. Fails as `pushItems` does.
