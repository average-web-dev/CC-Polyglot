---
module: devices/pocket_module
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket_module

An item that holds items, fluids or energy (a shulker box, the fluid tank, another mod's battery or tank item),
plugged into a pocket computer as a [module](../pocket.md#equipModule) or by crafting the item with the pocket computer.
As on a [turtle](./turtle_module.md), it is addressed and behaves like the placed block: its primary type is the one
the placed block has (`minecraft:shulker_box`, `cc_polyglot:tank`), or the item's id for an item that is no block (a
battery), and its device id is named after it. Its other types are `pocket_module` (`peripheral.find('pocket_module')`)
and what it holds (`inventory`, `fluid_storage`, `energy_storage`), with their functions, which move things between the
item and other devices (a pocket computer reaches no other devices yet, so for now these find no other end).

The item keeps what it holds when it is taken out and when the pocket computer is crafted or dropped. Any item that
holds something can be a module, also from a stack (the pocket computer takes one item, with what it holds); a data
pack excludes items with the item tag `cc_polyglot:pocket_equipment_excluded` (turtles and pocket computers are
excluded). A pocket computer has two module slots (more with an upgrade that adds some). A bucket is a tank of 1000 millibuckets that
stays the same device (type `minecraft:bucket`, the same id) when filling it swaps the item, as on a
[turtle](./turtle_module.md).

### Opening a box

`openInventory()` opens an equipped shulker box on the screen of the player carrying the pocket computer, as a placed
box opens. What the player moves changes the equipped box at once; the pocket computer cannot be moved, swapped or
dropped while the box is open, and the box closes when the pocket computer leaves the player's inventory or the box is
taken out. The service `pocket-inventory` (enabled on pocket computers) offers it on the action key "Pocket Action 1"
while a box is equipped, as a fallback that a program's own registration of that key replaces (see
[`pocket.registerAction`](../pocket.md#registerAction)).

### Fluids: a tank
A tank pumps and pours at what the player carrying the pocket computer looks at, within their reach, as a bucket in
their hand would: `pump()` takes from a tank, a cauldron or a source block of the world, `pour()` fills a tank or places
a source block (into the block looked at if it can be waterlogged, else in front of its face). The player does it
themself, so their protection and game mode apply. The pocket computer must be in their main hand or offhand
(`ERR_POCKET_NOT_HELD` otherwise). [`player.inspect()`](../player.md#inspect) tells what they look at.

### Energy: a battery
A pocket computer with an energy item among its modules is an energy item itself: a charger (another mod's energy
cube, a charging station) charges and empties the module through it. The charger upgrade charges the player's items
from it ([`player.chargeItem`](../player.md#chargeItem)).

## size {#size}

As on an [inventory](./inventory.md#size), for the module's item.

## list {#list}

As on an [inventory](./inventory.md#list), for the module's item.

## getItemDetail {#getItemDetail}

As on an [inventory](./inventory.md#getItemDetail), for the module's item.

## getItemLimit {#getItemLimit}

As on an [inventory](./inventory.md#getItemLimit), for the module's item.

## moveItems {#moveItems}

As on an [inventory](./inventory.md#moveItems), for the module's item.

## pushItems {#pushItems}

As on an [inventory](./inventory.md#pushItems), for the module's item.

## pullItems {#pullItems}

As on an [inventory](./inventory.md#pullItems), for the module's item.

## openInventory {#openInventory}

Opens the equipped shulker box on the screen of the player carrying the pocket computer. The pocket computer's own
screen is closed for it. Fails with `ERR_POCKET_NO_PLAYER` when no player carries the pocket computer (on a lectern,
dropped), `EBUSY` when the player has another screen open and `ENOTSUP` when the item is not a shulker box.

## tanks {#tanks}

As on a [fluid storage](./fluid_storage.md#tanks), for the module's item.

## pump {#pump}

Pumps fluid into the tank from what the player looks at: from a block that holds fluid (a tank, a cauldron), or a source
block of the world as a whole bucket (1000 millibuckets, which needs that much room). At most a limit. Gives the amount
pumped, 0 when there was nothing to pump (also when an entity is in the way). Fails with `ERR_POCKET_NO_SPACE`,
`ERR_POCKET_PROTECTED`, `ERR_POCKET_NO_PLAYER` or `ERR_POCKET_NOT_HELD`.

## pour {#pour}

Pours fluid from the tank into what the player looks at: into a block that holds fluid, or as a source block into the
world (a whole bucket, following a bucket's rules: it waterlogs, and water evaporates in the Nether). At most a limit,
and a fluid to pick one from a tank with several (by default the first). Gives the amount poured, 0 when the tank holds
none of it or less than a bucket for the world. Fails with `ERR_POCKET_NO_SPACE`, `ERR_POCKET_PROTECTED`,
`ERR_POCKET_OBSTRUCTED`, `ERR_POCKET_NO_PLAYER` or `ERR_POCKET_NOT_HELD`.

## getTanks {#getTanks}

As on a [fluid storage](./fluid_storage.md#getTanks), for the module's item.

## getCapacity {#getCapacity}

As on a [fluid storage](./fluid_storage.md#getCapacity), for the module's item.

## getFluidLimits {#getFluidLimits}

As on a [fluid storage](./fluid_storage.md#getFluidLimits), for the module's item.

## pushFluid {#pushFluid}

As on a [fluid storage](./fluid_storage.md#pushFluid), for the module's item.

## pullFluid {#pullFluid}

As on a [fluid storage](./fluid_storage.md#pullFluid), for the module's item.

## getEnergy {#getEnergy}

As on an [energy storage](./energy_storage.md#getEnergy), for the module's item.

## getEnergyCapacity {#getEnergyCapacity}

As on an [energy storage](./energy_storage.md#getEnergyCapacity), for the module's item.

## getEnergyLimits {#getEnergyLimits}

As on an [energy storage](./energy_storage.md#getEnergyLimits), for the module's item.

## pushEnergy {#pushEnergy}

As on an [energy storage](./energy_storage.md#pushEnergy), for the module's item.

## pullEnergy {#pullEnergy}

As on an [energy storage](./energy_storage.md#pullEnergy), for the module's item.
