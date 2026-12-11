---
module: devices/turtle_equipment
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle_equipment

An item that holds items, fluids or energy (a shulker box, the fluid tank, another mod's battery or tank item),
equipped on a turtle. Its other types say what it holds (`inventory`, `fluid_storage`, `energy_storage`); it has their
functions, which move things between the item and other devices, plus functions for the turtle itself. Pushing always
moves out of the equipped item, pulling into it. Transfers start from the equipped item only: another device cannot
name it yet.

The item keeps what it holds when it is unequipped and when the turtle is broken. Any item that holds something can be
equipped, also from a stack (the turtle takes one item, with what it holds); a data pack excludes items with the item
tag `cc_polyglot:turtle_equipment_excluded` (buckets are excluded).

### Items: a shulker box
27 slots, counted from 1, as in the turtle. Items move between the box and the turtle's slots (by default the
selected one); a shulker box does not take another one.

### Fluids: the tank
The fluid tank (crafted from copper, glass and a bucket) holds 8000 millibuckets of one fluid. Placed as a block it
keeps its fluid and is a `fluid_storage` of its own. Equipped, it pumps fluid from the block in front (above, below):
a source block as a whole bucket, or from a block that holds fluid; pours it back into such a block or as a source
block where a bucket could place one; fills and empties fluid containers in the turtle's slots (one of a stack of
buckets); and burns fuel fluids as the turtle's energy (1000 millibuckets of lava give as much as a lava bucket). Other
mods' pipes and tanks see the tank item as a fluid container.

### Energy: a battery
Energy moves between the item and the turtle, in either direction, only when a program asks: nothing is charged on
its own.

### Results and errors
A move gives the amount moved, 0 when there was nothing to do (an empty tank or slot, no room, a source block and a
limit below 1000). A world that refuses fails with a code: `ERR_TURTLE_NO_SPACE` (another fluid or full),
`ERR_TURTLE_PROTECTED`, `ERR_TURTLE_OBSTRUCTED` (no fluid can be placed there), `ERR_TURTLE_NOT_FUEL` (burning a fluid
that does not burn).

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

## pushItemsToTurtle {#pushItemsToTurtle}

<!-- seed -->
Move items from the equipped item into the turtle's inventory.

## pullItemsFromTurtle {#pullItemsFromTurtle}

<!-- seed -->
Move items from the turtle's inventory into the equipped item.

## tanks {#tanks}

<!-- seed -->
Get all "tanks" in this fluid storage.

## getTanks {#getTanks}

<!-- seed -->
Get every tank of this fluid storage, empty ones included, in order (the first entry is tank 1 of tanks).

## getCapacity {#getCapacity}

<!-- seed -->
Get the capacity of all tanks together.

## getFluidLimits {#getFluidLimits}

<!-- seed -->
Get what this storage allows for a fluid: whether fluids may go in and out at all, and how much of the fluid one transfer would move right now.

## pushFluid {#pushFluid}

<!-- seed -->
Move a fluid from one fluid container to another connected one.

## pullFluid {#pullFluid}

<!-- seed -->
Move a fluid from a connected fluid container into this one.

## pump {#pump}

<!-- seed -->
Pump fluid in from the block in front of the turtle: a tank or cauldron, or a source block of the world (a whole bucket, 1000 mB, which needs room for 1000 mB).

## pumpUp {#pumpUp}

<!-- seed -->
Pump fluid in from the block above the turtle.

## pumpDown {#pumpDown}

<!-- seed -->
Pump fluid in from the block below the turtle.

## pour {#pour}

<!-- seed -->
Pour fluid out into the block in front of the turtle: into a tank or cauldron, or as a source block into the world (a whole bucket, 1000 mB, following the rules of a bucket: it waterlogs, and water evaporates in the Nether).

## pourUp {#pourUp}

<!-- seed -->
Pour fluid out into the block above the turtle.

## pourDown {#pourDown}

<!-- seed -->
Pour fluid out into the block below the turtle.

## fill {#fill}

<!-- seed -->
Fill an item in the turtle's inventory from this tank: an empty bucket becomes a water bucket, an item tank takes what fits.

## drain {#drain}

<!-- seed -->
Drain an item in the turtle's inventory into this tank: a water bucket becomes an empty bucket.

## refuel {#refuel}

<!-- seed -->
Burn fluid from this tank as the turtle's fuel.

## getEnergy {#getEnergy}

<!-- seed -->
Get the energy of this block.

## getEnergyCapacity {#getEnergyCapacity}

<!-- seed -->
Get the maximum amount of energy this block can store.

## getEnergyLimits {#getEnergyLimits}

<!-- seed -->
Get what this storage allows: whether energy may go in and out at all, and how much one transfer would move right now (as far as the free space and the stored energy allow).

## pushEnergy {#pushEnergy}

<!-- seed -->
Move energy from this storage to another connected one.

## pullEnergy {#pullEnergy}

<!-- seed -->
Move energy from another connected storage into this one.

## pushEnergyToTurtle {#pushEnergyToTurtle}

<!-- seed -->
Charge the turtle from the equipped item.

## pullEnergyFromTurtle {#pullEnergyFromTurtle}

<!-- seed -->
Charge the equipped item from the turtle's energy.
