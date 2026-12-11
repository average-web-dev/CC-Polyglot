---
module: peripheral
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# peripheral

<!-- seed -->
Devices on the computer's sides and behind wired modems: `import peripheral from 'peripheral'`.

- `list()`: `{ id, uuid, types, path }` of every device (`monitor_3`, `/dev/monitor0`).
- `wrap(device)` returns an object with the device's methods; `find(type)` wraps every device of a type.
- `call(device, method, ...args)`, `hasType(device, type)`, `getType(device)`, `getMethods(device)`,
  `getDeviceOn(side)`, `getUuid(device)`.
- `on('attach' | 'detach', (id) => …)`.

A device is named by its id, its UUID, its `/dev` path (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) or the side it is
on. The id and the UUID are stored with the device: a block keeps them until it is broken, a turtle or pocket upgrade
while it is equipped. The UUID is random, like a Linux file system's.

### Storages

Blocks that hold items, fluids or energy, from vanilla or other mods, are devices with the types `inventory`,
`fluid_storage` and `energy_storage` (a block may have several), on NeoForge and Fabric alike. Amounts of fluid are
millibuckets, energy is FE (Tech Reborn Energy on Fabric, the same unit).

- `inventory`: `size()`, `list()`, `getItemDetail(slot)`, `getItemLimit(slot)`, `pushItems(to, slot, limit?, toSlot?)`,
  `pullItems(from, slot, limit?, toSlot?)`.
- `fluid_storage`: `tanks()` (the non-empty tanks), `getTanks()` (every tank with `name`, `amount`, `capacity`),
  `getCapacity()`, `getFluidLimits(fluid?)`, `pushFluid(to, limit?, fluid?)`, `pullFluid(from, limit?, fluid?)`; any
  amount of millibuckets moves.
- `energy_storage`: `getEnergy()`, `getEnergyCapacity()`, `getEnergyLimits()`, `pushEnergy(to, limit?)`,
  `pullEnergy(from, limit?)`.

`to` and `from` name another device of the computer (next to it or behind a wired modem): a computer holds nothing
itself, so it moves things between devices. The limits say whether a storage takes things in and gives them out at
all (`canInsert`, `canExtract`) and how much one move would take or give right now (`maxInsert`, `maxExtract`).

### The compass

A compass equipped on a turtle or a pocket computer is a `compass` device. `getTarget()` returns where its needle
points, as a direction of length 1 (never a position or a distance), or `null` where the needle would spin:

- a compass points towards the world spawn, a recovery compass (pocket computers only) towards the holder's last death
  point, both horizontally (`y` is 0);
- a lodestone compass points straight at its lodestone, also up or down. Once the lodestone is destroyed it forgets it.

Two readings at different places, with `gps`, give the target's position.

### Items equipped on a turtle

An item that holds items, fluids or energy (a shulker box, a fluid tank, another mod's battery or tank item) can be
equipped on a turtle (`equipLeft()` / `equipRight()`, or `equip`). It is then a `turtle_equipment` device whose other
types say what it holds: `inventory`, `fluid_storage`, `energy_storage`. It has those types' methods, which move things
between the item and other devices (`pushItems`, `pullFluid`, `pushEnergy`, … with a device's id), plus methods for
the turtle itself. "Push" always moves out of the equipped item, "pull" into it. The transfers go from the equipped
item only: a block's device cannot name it yet (a chest's `pushItems('turtle_equipment_0')` fails, the box's
`pullItems('chest_0', …)` works).

The item keeps what it holds when it is unequipped, and when the turtle is broken. Any item that holds something can be
equipped, also from a stack (the turtle takes one item, with what it holds); a datapack excludes items with the item
tag `cc_polyglot:turtle_equipment_excluded` (buckets are excluded).

### Items: a shulker box

Slots count from 1, as in the turtle:

- `size()` (27), `list()` (the non-empty slots), `getItemDetail(slot)`;
- `pullItemsFromTurtle(fromSlot?, limit?, toSlot?)` moves items from the turtle (default: its selected slot) into the
  box, `pushItemsToTurtle(fromSlot, limit?, toSlot?)` from the box into the turtle. Both return how many items moved,
  `0` when none did (an empty slot, no room; a shulker box does not take another one).

### Fluids: a tank

The fluid tank (crafted from copper, glass and a bucket) holds 8000 mB of one fluid. Amounts are in millibuckets (mB),
a bucket is 1000. Placed as a block it keeps its fluid and is a `fluid_storage` device of its own; equipped on a
turtle it has these methods:

- `tanks()` (`{ 1: { name, amount } }`, empty when the tank is), `getTanks()`, `getCapacity()` (8000);
- `pump(limit?)` / `pumpUp` / `pumpDown` take fluid from the block in front (above, below): a source block as a whole
  bucket (it is gone afterwards), or from a block that holds fluid (a cauldron, a modded tank);
- `pour(limit?)` / `pourUp` / `pourDown` put it back: into a block that holds fluid, or as a source block where a
  bucket could place one;
- `fill(slot?, limit?)` fills the fluid container in the turtle's slot (default: the selected one) from the tank,
  `drain(slot?, limit?)` empties it into the tank. Of a stack of buckets one is filled; it goes back into the
  inventory (or is dropped when there is no room);
- `refuel(limit?)` burns fuel fluid (lava: 1000 mB give as much as a lava bucket) as the turtle's energy, no more than
  it has room for. `refuel --tank` does the same from the shell.

Each returns the amount moved, `0` when there was nothing to do (an empty tank or slot, a source block and a limit
below 1000). A world that refuses throws an error with a `code`: `ERR_TURTLE_NO_SPACE` (the tank or the target holds
another fluid or is full), `ERR_TURTLE_PROTECTED`, `ERR_TURTLE_OBSTRUCTED` (no fluid can be placed there),
`ERR_TURTLE_NOT_FUEL` (`refuel` with a fluid that does not burn).

Other mods' fluid pipes and tanks see the tank item as a fluid container.

### Energy: a battery

- `getEnergy()`, `getEnergyCapacity()`, `getEnergyLimits()`;
- `pushEnergyToTurtle(limit?)` charges the turtle from the item, `pullEnergyFromTurtle(limit?)` charges the item from
  the turtle's energy. Both return the energy moved, `0` when the turtle needs no energy. `refuel --battery` charges
  the turtle from every equipped battery.

Nothing is charged on its own: energy moves only when a program asks.

## list {#list}

<!-- seed -->
Every attached device, sorted by id.

## get {#get}

<!-- seed -->
A device by id, UUID or /dev path, or undefined if it is not attached.

## wrap {#wrap}

<!-- seed -->
A device's methods as an object (`wrap('monitor_0').setTextScale(2)`), or undefined if it is not attached.
Typed by the id or path: `wrap('/dev/monitor0')` is a `MonitorPeripheral`.

## find {#find}

<!-- seed -->
Every device of a type (primary or additional), wrapped; `filter` picks some of them.

## on {#on}

<!-- seed -->
Listen to devices being attached ('attach') and detached ('detach'), on a side or through a cable. Like
`system.on` (they are the events `device_attach` / `device_detach`): the listener belongs to the calling thread.

## once {#once}

<!-- seed -->


## off {#off}

<!-- seed -->


## getNames {#getNames}

<!-- seed -->
The ids of every attached device, on a side or reached through a network, sorted.

## getDeviceOn {#getDeviceOn}

<!-- seed -->
The id of the device on a side.

## getUuid {#getUuid}

<!-- seed -->
The UUID of a device: kept with the device next to its id, like a Linux file system's UUID.

## isPresent {#isPresent}

<!-- seed -->
Whether a device is attached.

## getType {#getType}

<!-- seed -->
The types of a device: its primary type first, then any additional types.

## hasType {#hasType}

<!-- seed -->
Whether a device has a type (primary or additional).

## getMethods {#getMethods}

<!-- seed -->
The names of the methods a device provides.

## call {#call}

<!-- seed -->
Call a method of a device.
