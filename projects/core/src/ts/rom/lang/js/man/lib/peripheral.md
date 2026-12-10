# peripheral

Devices on the computer's sides and behind wired modems: `import peripheral from 'peripheral'`.

- `list()`: `{ id, uuid, types, path }` of every device (`monitor_3`, `/dev/monitor0`).
- `wrap(device)` returns an object with the device's methods; `find(type)` wraps every device of a type.
- `call(device, method, ...args)`, `hasType(device, type)`, `getType(device)`, `getMethods(device)`,
  `getDeviceOn(side)`, `getUuid(device)`.
- `on('attach' | 'detach', (id) => …)`.

A device is named by its id, its UUID, its `/dev` path (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) or the side it is
on. The id and the UUID are stored with the device: a block keeps them until it is broken, a turtle or pocket upgrade
while it is equipped. The UUID is random, like a Linux file system's.

## Storages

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

```js
let [cell] = peripheral.find('energy_storage');
let [machine] = peripheral.find('energy_storage', (device) => device !== cell);
cell.pushEnergy(machine.id, 1000);
```

## The compass

A compass equipped on a turtle or a pocket computer is a `compass` device. `getTarget()` returns where its needle
points, as a direction of length 1 (never a position or a distance), or `null` where the needle would spin:

- a compass points towards the world spawn, a recovery compass (pocket computers only) towards the holder's last death
  point, both horizontally (`y` is 0);
- a lodestone compass points straight at its lodestone, also up or down. Once the lodestone is destroyed it forgets it.

Two readings at different places, with `gps`, give the target's position.

## A shulker box on a turtle

A shulker box (any colour) equipped on a turtle is a `turtle_storage` device. It has an inventory's methods, but moves
items between the box and the turtle's own inventory; slots count from 1, as in the turtle:

- `size()` (27), `list()` (the non-empty slots), `getItemDetail(slot)`;
- `pullItems(fromSlot?, limit?, toSlot?)` moves items from the turtle (default: its selected slot) into the box,
  `pushItems(fromSlot, limit?, toSlot?)` from the box into the turtle. Both return how many items moved, `0` when none
  did (an empty slot, no room; a shulker box does not take another one).

```ts
import peripheral from 'peripheral';

let [box] = peripheral.find('turtle_storage');
for (let slot = 1; slot <= 16; slot++) box?.pullItems(slot);
```

The box keeps its contents when it is unequipped, and when the turtle is broken. It is equipped with `equipLeft()` /
`equipRight()` (or `equip`); there is no crafting recipe for a turtle with a shulker box.

## See also

`peripherals`, `monitor`, `mount`, `eject`.
