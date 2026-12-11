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
Slots count from 1. Items move between this inventory and another device of the computer (next to it or behind a
wired modem), which is named by its id: a computer holds nothing itself, so it moves things between devices.

## size {#size}

<!-- seed -->
Get the size of this inventory.

## list {#list}

<!-- seed -->
List all items in this inventory.

## getItemDetail {#getItemDetail}

<!-- seed -->
Get detailed information about an item.

## getItemLimit {#getItemLimit}

<!-- seed -->
Get the maximum number of items which can be stored in this slot.

## pushItems {#pushItems}

<!-- seed -->
Push items from one inventory to another connected one.

## pullItems {#pullItems}

<!-- seed -->
Pull items from a connected inventory into this one.
