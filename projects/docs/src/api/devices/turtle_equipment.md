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
equipped on a turtle. It is addressed and behaves like the placed block: its primary type is the one the placed block
has (`minecraft:shulker_box` for a box of any colour, `cc_polyglot:tank`), or the item's id for an item that is no
block (a battery), and its device id is named after it (`cc_polyglot:tank_0`, `/dev/tank0`; an id from before stays,
`turtle_equipment_0`). Other devices name it by that id, as they name a block. Its other types are `turtle_equipment`
(find them all with `peripheral.find('turtle_equipment')`) and what it holds (`inventory`, `fluid_storage`,
`energy_storage`); it has their functions, which move things between the item and other devices, plus functions for the turtle itself. Pushing always
moves out of the equipped item, pulling into it. Other methods a mod gives its placed block are not there yet (an
equipped item has only what it holds); mods will be able to add them through the API later.

The item keeps what it holds when it is unequipped and when the turtle is broken. Any item that holds something can be
equipped, also from a stack (the turtle takes one item, with what it holds); a data pack excludes items with the item
tag `cc_polyglot:turtle_equipment_excluded` (turtles and pocket computers are excluded).

A bucket is equipment too, a tank of 1000 millibuckets: it takes and gives whole buckets only (250 millibuckets are
refused). Filling or emptying it swaps the item (a bucket becomes a water bucket), but the device stays the same:
its type is `minecraft:bucket` whether it is empty or full, it keeps its id, and a wrapped device keeps working.

### Items: a shulker box
27 slots, counted from 0 (from 1 in Lua), as in the turtle. Items move between the box and the turtle's slots (by default the
selected one); a shulker box does not take another one.

### Fluids: the tank
The fluid tank (crafted from copper, glass and a bucket) holds 8000 millibuckets of one fluid. Placed as a block it
keeps its fluid and is a `fluid_storage` of its own. Equipped, it pumps fluid from the block in front (above, below):
a source block as a whole bucket, or from a block that holds fluid; pours it back into such a block or as a source
block where a bucket could place one; fills and empties fluid containers in the turtle's slots (one of a stack of
buckets); and burns fuel fluids as the turtle's energy (1000 millibuckets of lava give as much as a lava bucket). Other
mods' pipes and tanks see the tank item as a fluid container.

The multi-tank (a tank in glass and copper) holds up to eight different fluids at once, 8000 millibuckets in all, and
is only an item. Equipped, it does all the tank does; `tanks` lists its fluids in the order they came in, and pumping,
pouring or filling a bucket takes the first, burning the first that is fuel. A fluid that runs out leaves its place to
the ones after it.

Only while it is equipped on a turtle, the blocks around the turtle reach the tank too: pipes and pumps fill it and
drain it through the turtle's sides, and a player fills or empties a bucket on it by right-clicking the turtle (when
nothing moves, the turtle's inventory opens as before). Each side of the turtle has its own fill and drain rate for
each tank, in millibuckets per tick: `setFillRate` / `setDrainRate`, capped by the server's maximum (1000 by default,
the server options `max_fluid_fill_rate` and `max_fluid_drain_rate`). By default every side may fill a tank and none
may drain it (`default_fluid_fill_rate`, `default_fluid_drain_rate`); the rates go back to these whenever a tank is
equipped. `transferFluid` and `absorbFluid` move fluid between the tank and the block on a side at once.

### Energy: a battery
Energy moves between the item and the turtle, in either direction, only when a program asks: nothing is charged on
its own.

### Results and errors
A move gives the amount moved, 0 when there was nothing to do (an empty tank or slot, no room, a source block and a
limit below 1000). A world that refuses fails with a code: `ERR_TURTLE_NO_SPACE` (another fluid or full),
`ERR_TURTLE_PROTECTED`, `ERR_TURTLE_OBSTRUCTED` (no fluid can be placed there), `ERR_TURTLE_NOT_FUEL` (burning a fluid
that does not burn).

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

## pushItemsToTurtle {#pushItemsToTurtle}

Moves items from a slot of the equipped item into the turtle: at most a limit (by default a stack), into a slot of the turtle or wherever they fit. Gives the number moved, 0 when nothing moved. Fails for a slot out of range.

## pullItemsFromTurtle {#pullItemsFromTurtle}

Moves items from a slot of the turtle (by default the selected one) into the equipped item: at most a limit, into a slot or wherever they fit. Gives the number moved, 0 when nothing moved.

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

## pump {#pump}

Pumps fluid into the tank from the block in front: from a block that holds fluid (a tank, a cauldron), or a source block of the world as a whole bucket (1000 millibuckets, which needs that much room). At most a limit. Gives the amount pumped, 0 when there was nothing to pump. Fails with `ERR_TURTLE_NO_SPACE` or `ERR_TURTLE_PROTECTED`.

## pumpUp {#pumpUp}

Pumps from the block above, as `pump` does.

## pumpDown {#pumpDown}

Pumps from the block below, as `pump` does.

## pour {#pour}

Pours fluid from the tank into the block in front: into a block that holds fluid, or as a source block into the world (a whole bucket, following a bucket's rules: it waterlogs, and water evaporates in the Nether). At most a limit, and a fluid to pick one from a tank with several (by default the first). Gives the amount poured, 0 when the tank holds none of it or less than a bucket for the world. Fails with `ERR_TURTLE_NO_SPACE`, `ERR_TURTLE_PROTECTED` or `ERR_TURTLE_OBSTRUCTED`.

## pourUp {#pourUp}

Pours into the block above, as `pour` does.

## pourDown {#pourDown}

Pours into the block below, as `pour` does.

## fill {#fill}

Fills a fluid container in a slot of the turtle (by default the selected one) from the tank: an empty bucket becomes a full one (one of a stack), a tank item takes what fits. Gives the amount moved, 0 when the tank or the slot is empty. Fails when the slot holds no fluid container or the item has no room.

## drain {#drain}

Empties a fluid container in a slot of the turtle into the tank: a full bucket becomes an empty one. Gives the amount moved, 0 when the item or the slot is empty. Fails when the slot holds no fluid container or the tank has no room.

## burn {#burn}

Burns fluid from the tank in the turtle's burner as one flame: the fluid (by default 1000 mB; of a multi-tank the first fluid that is fuel, or the one named) is drained at once, and its energy comes in over time at the turtle's burn rate, as a bucket in the burner burns. A millibucket gives a thousandth of what its bucket gives (lava: 100 FE). Gives the amount drained, 0 when the tank holds none. Fails with `ERR_TURTLE_NOT_FUEL` for a fluid that does not burn, and with `ERR_TURTLE_BUSY` while a flame burns or a tank feeds the burner.

## feedBurner {#feedBurner}

Lets the tank feed the turtle's burner a millibucket of its fuel at a time whenever the turtle has room for more energy, or stops it. The feed pauses while the turtle is full and ends when the tank holds no more fuel or is unequipped; meanwhile `turtle.burn()` fails with `ERR_TURTLE_BUSY`. Fails with `ERR_TURTLE_NOT_FUEL` when the tank holds no fuel, and with `ERR_TURTLE_BUSY` while another flame burns or the other tank feeds.

## setFillRate {#setFillRate}

Sets how much fluid a block on a side of the turtle (front, back, left, right, top, bottom) may put into this tank, in millibuckets per tick; 0 closes that side for filling. Capped by the server's maximum.

## getFillRate {#getFillRate}

How much fluid a block on a side of the turtle may put into this tank, in millibuckets per tick.

## setDrainRate {#setDrainRate}

Sets how much fluid a block on a side of the turtle may take out of this tank, in millibuckets per tick; 0 closes that side for draining. Capped by the server's maximum.

## getDrainRate {#getDrainRate}

How much fluid a block on a side of the turtle may take out of this tank, in millibuckets per tick.

## getMaxFillRate {#getMaxFillRate}

The server's maximum fill rate, in millibuckets per tick (1000 by default).

## getMaxDrainRate {#getMaxDrainRate}

The server's maximum drain rate, in millibuckets per tick (1000 by default).

## transferFluid {#transferFluid}

Moves fluid from the tank into the block on a side of the turtle (a tank, a machine) at once: at most an amount (by default the server's maximum drain rate, which also caps it), of one fluid if one is named (`"minecraft:water"`). The side's drain rate does not apply. Gives the amount moved, 0 when nothing moved. Fails for an unknown fluid.

## absorbFluid {#absorbFluid}

Moves fluid from the block on a side of the turtle into the tank at once, as `transferFluid` does the other way, capped by the server's maximum fill rate.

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

## pushEnergyToTurtle {#pushEnergyToTurtle}

Charges the turtle from the equipped item, at most a limit (by default as much as the turtle has room for) and at most the turtle's [maximum charge rate](../turtle.md#getMaxChargeRate) in one call. Gives the energy moved, 0 when the item is empty or the turtle full.

## pullEnergyFromTurtle {#pullEnergyFromTurtle}

Charges the equipped item from the turtle's energy, at most a limit (by default as much as the item has room for) and at most the turtle's [maximum discharge rate](../turtle.md#getMaxDischargeRate) in one call. Gives the energy moved, 0 when the item is full or the turtle empty.
