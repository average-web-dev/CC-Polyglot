---
module: devices/pocket_equipment
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket_equipment

An item that holds items, fluids or energy (a shulker box, the fluid tank, another mod's battery or tank item),
equipped in a slot of a pocket computer with `pocket.equip(side?)` or by crafting the item with the pocket computer.
As on a [turtle](./turtle_equipment.md), it is addressed and behaves like the placed block: its primary type is the one
the placed block has (`minecraft:shulker_box`, `cc_polyglot:tank`), or the item's id for an item that is no block (a
battery), and its device id is named after it. Its other types are `pocket_equipment` (`peripheral.find('pocket_equipment')`)
and what it holds (`inventory`, `fluid_storage`, `energy_storage`), with their functions, which move things between the
item and other devices (a pocket computer reaches no other devices yet, so for now these find no other end).

The item keeps what it holds when it is unequipped and when the pocket computer is crafted or dropped. Any item that
holds something can be equipped, also from a stack (the pocket computer takes one item, with what it holds); a data
pack excludes items with the item tag `cc_polyglot:pocket_equipment_excluded` (turtles and pocket computers are
excluded). A pocket computer has two slots (`top` and `bottom`, for now), so it carries up to two items. A bucket is a tank of 1000 millibuckets that
stays the same device (type `minecraft:bucket`, the same id) when filling it swaps the item, as on a
[turtle](./turtle_equipment.md).

### Opening a box

`openInventory()` opens an equipped shulker box on the screen of the player carrying the pocket computer, as a placed
box opens. What the player moves changes the equipped box at once; the pocket computer cannot be moved, swapped or
dropped while the box is open, and the box closes when the pocket computer leaves the player's inventory or the box is
unequipped. The service `pocket-inventory` (enabled on pocket computers) offers it on the action key "Pocket Action 1"
while a box is equipped, as a fallback that a program's own registration of that key replaces (see
[`pocket.registerAction`](../pocket.md#registerAction)).

### Energy: a battery
A pocket computer carrying an energy item is an energy item itself: a charger (another mod's energy cube, a charging
station) charges and empties the equipped item through it.

## size {#size}

As on an [inventory](./inventory.md#size), for the equipped item.

## list {#list}

As on an [inventory](./inventory.md#list), for the equipped item.

## getItemDetail {#getItemDetail}

As on an [inventory](./inventory.md#getItemDetail), for the equipped item.

## getItemLimit {#getItemLimit}

As on an [inventory](./inventory.md#getItemLimit), for the equipped item.

## moveItems {#moveItems}

As on an [inventory](./inventory.md#moveItems), for the equipped item.

## pushItems {#pushItems}

As on an [inventory](./inventory.md#pushItems), for the equipped item.

## pullItems {#pullItems}

As on an [inventory](./inventory.md#pullItems), for the equipped item.

## openInventory {#openInventory}

Opens the equipped shulker box on the screen of the player carrying the pocket computer. The pocket computer's own
screen is closed for it. Fails with `ERR_POCKET_NO_PLAYER` when no player carries the pocket computer (on a lectern,
dropped), `EBUSY` when the player has another screen open and `ENOTSUP` when the item is not a shulker box.

## tanks {#tanks}

As on a [fluid storage](./fluid_storage.md#tanks), for the equipped item.

## getTanks {#getTanks}

As on a [fluid storage](./fluid_storage.md#getTanks), for the equipped item.

## getCapacity {#getCapacity}

As on a [fluid storage](./fluid_storage.md#getCapacity), for the equipped item.

## getFluidLimits {#getFluidLimits}

As on a [fluid storage](./fluid_storage.md#getFluidLimits), for the equipped item.

## pushFluid {#pushFluid}

As on a [fluid storage](./fluid_storage.md#pushFluid), for the equipped item.

## pullFluid {#pullFluid}

As on a [fluid storage](./fluid_storage.md#pullFluid), for the equipped item.

## getEnergy {#getEnergy}

As on an [energy storage](./energy_storage.md#getEnergy), for the equipped item.

## getEnergyCapacity {#getEnergyCapacity}

As on an [energy storage](./energy_storage.md#getEnergyCapacity), for the equipped item.

## getEnergyLimits {#getEnergyLimits}

As on an [energy storage](./energy_storage.md#getEnergyLimits), for the equipped item.

## pushEnergy {#pushEnergy}

As on an [energy storage](./energy_storage.md#pushEnergy), for the equipped item.

## pullEnergy {#pullEnergy}

As on an [energy storage](./energy_storage.md#pullEnergy), for the equipped item.
