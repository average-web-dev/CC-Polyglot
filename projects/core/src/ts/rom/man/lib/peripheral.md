# peripheral

Devices on the computer's sides and behind wired modems: `import peripheral from 'peripheral'`.

- `list()`: `{ id, uuid, types, path }` of every device (`monitor_3`, `/dev/monitor0`).
- `wrap(device)` returns an object with the device's methods; `find(type)` wraps every device of a type.
- `call(device, method, ...args)`, `hasType(device, type)`, `getType(device)`, `getMethods(device)`,
  `getDeviceOn(side)`, `getUuid(device)`.
- `on('attach' | 'detach', (id) => …)`.

A device is named by its id, its UUID, its `/dev` path (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) or the side it is
on. The id and the UUID are stored with the device: a block keeps them until it is broken, a turtle's module or a pocket
upgrade while it is plugged in. The UUID is random, like a Linux file system's.

## Storages

Blocks that hold items, fluids or energy, from vanilla or other mods, are devices with the types `inventory`,
`fluid_storage` and `energy_storage` (a block may have several), on NeoForge and Fabric alike. Amounts of fluid are
millibuckets, energy is FE (Tech Reborn Energy on Fabric, the same unit).

- `inventory`: `size()`, `list()`, `getItemDetail(slot)`, `getItemLimit(slot)`, `pushItems(to, slot, limit?, toSlot?)`,
  `pullItems(from, slot, limit?, toSlot?)`, `moveItems(slot, limit?, toSlot?)` (within the inventory; without `toSlot`
  onto stacks of the same item, then into empty slots).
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

A compass in a turtle's module slot or on a pocket computer is a `compass` device. `getTarget()` returns where its needle
points, as a direction of length 1 (never a position or a distance), or `null` where the needle would spin:

- a compass points towards the world spawn, a recovery compass (pocket computers only) towards the holder's last death
  point, both horizontally (`y` is 0);
- a lodestone compass points straight at its lodestone, also up or down. Once the lodestone is destroyed it forgets it.

Two readings at different places, with `gps`, give the target's position.

## A turtle's modules

An item that holds items, fluids or energy (a shulker box, a fluid tank, another mod's battery or tank item) can be
plugged into a turtle as a module (`turtle.equipModule()`, or `equip`). It is then a device on no side that is
addressed and behaves like the placed block: its type is the placed block's (`minecraft:shulker_box` for a box of any
colour, `cc_polyglot:tank`), or the item's id for an item that is no block, its id is named after it
(`cc_polyglot:tank_0`), and its other types are `turtle_module` and what it holds: `inventory`, `fluid_storage`,
`energy_storage`. It has those types' methods, which move things between the item and other devices (`pushItems`,
`pullFluid`, `pushEnergy`, … with a device's id), plus methods for the turtle itself. "Push" always moves out of the
item, "pull" into it. Other devices name it by its id as they name a block (a chest's
`pushItems('minecraft:shulker_box_0', 1)` fills the box). Other methods a mod gives its placed block are not there
yet; mods will be able to add them through the API later.

The item keeps what it holds when it is taken out, and when the turtle is broken. Any item that holds something can be
a module, also from a stack (the turtle takes one item, with what it holds); a datapack excludes items with the item
tag `cc_polyglot:turtle_equipment_excluded` (turtles and pocket computers are excluded).

A bucket is a module too, a tank of 1000 millibuckets: it takes and gives whole buckets only (250 millibuckets are
refused). Filling or emptying it swaps the item (a bucket becomes a water bucket), but the device stays the same:
its type is `minecraft:bucket` whether it is empty or full, it keeps its id, and a wrapped device keeps working.

The same items are modules of a pocket computer (`pocket.equipModule(slot?)`), one taken from a stack; there they are
a `pocket_module` (item tag `cc_polyglot:pocket_equipment_excluded`: turtles, pocket computers). With an energy
item among its modules, the pocket computer is an energy item itself, which a charger charges.

### Items: a shulker box

Slots count from 0 (from 1 in Lua), as in the turtle:

- `size()` (27), `list()` (a `Map` of the non-empty slots), `getItemDetail(slot)`;
- `pullItemsFromTurtle(fromSlot?, limit?, toSlot?)` moves items from the turtle (default: its selected slot) into the
  box, `pushItemsToTurtle(fromSlot, limit?, toSlot?)` from the box into the turtle. Both return how many items moved,
  `0` when none did (an empty slot, no room; a shulker box does not take another one).

```ts
import peripheral from 'peripheral';

let [box] = peripheral.find('turtle_module', (d) => d.types.includes('inventory'));
for (let slot = 0; slot < 16; slot++) box?.pullItemsFromTurtle?.(slot);
```

### Fluids: a tank

The fluid tank (crafted from copper, glass and a bucket) holds 8000 mB of one fluid. Amounts are in millibuckets (mB),
a bucket is 1000. Placed as a block it keeps its fluid and is a `fluid_storage` device of its own; as a turtle's
module it has these methods:

- `tanks()` (`{ 1: { name, amount } }`, empty when the tank is), `getTanks()`, `getCapacity()` (8000);
- `pump(limit?)` / `pumpUp` / `pumpDown` take fluid from the block in front (above, below): a source block as a whole
  bucket (it is gone afterwards), or from a block that holds fluid (a cauldron, a modded tank);
- `pour(limit?)` / `pourUp` / `pourDown` put it back: into a block that holds fluid, or as a source block where a
  bucket could place one;
- `fill(slot?, limit?)` fills the fluid container in the turtle's slot (default: the selected one) from the tank,
  `drain(slot?, limit?)` empties it into the tank. Of a stack of buckets one is filled; it goes back into the
  inventory (or is dropped when there is no room);
- `burn(mb?, fluid?)` burns fuel fluid (by default 1000 mB of the first fuel) in the turtle's burner as one flame:
  drained at once, its energy comes in over time (lava: 100 FE per mB). `feedBurner(on)` lets the tank feed the burner
  a millibucket at a time while the turtle has room, until it is switched off, empty or taken out. One flame burns at
  a time (`ERR_TURTLE_BUSY`). `refuel --tank` burns from the shell.

Each returns the amount moved, `0` when there was nothing to do (an empty tank or slot, a source block and a limit
below 1000). A world that refuses throws an error with a `code`: `ERR_TURTLE_NO_SPACE` (the tank or the target holds
another fluid or is full), `ERR_TURTLE_PROTECTED`, `ERR_TURTLE_OBSTRUCTED` (no fluid can be placed there),
`ERR_TURTLE_NOT_FUEL` (`burn` or `feedBurner` with a fluid that does not burn), `ERR_TURTLE_BUSY` (the burner burns).

```ts
import peripheral from 'peripheral';

let [tank] = peripheral.find('turtle_module', (d) => d.types.includes('fluid_storage'));
if (tank && tank.pumpDown!() > 0) console.log(tank.tanks!()[1]);
```

Other mods' fluid pipes and tanks see the tank item as a fluid container.

### Energy: a battery

- `getEnergy()`, `getEnergyCapacity()`, `getEnergyLimits()`, `pushEnergy()` / `pullEnergy()` as for a placed block.

A battery module is part of the turtle's energy: `turtle.getEnergy()`, `getEnergyCapacity()` and the rates are the
sums of the turtle's own and its batteries', and energy coming in or going out is shared by capacity, so all keep the
same fill ratio. Every tick the turtle evens out what drifted (a battery just plugged in): with a battery at the
turtle's rates, between batteries at theirs. A pocket computer's energy is the sum of its batteries
(`pocket.getEnergy()`). Energy tools never count.

## Another turtle

A turtle next to a computer (or on its wired network) is a `turtle` device, and a `computer` and an `inventory` (its
9 or 16 slots) as well. It reaches what hoppers and pipes never see: `getUpgrades()` and `getModules()` (`{ size, items }`,
items a `Map` by slot), `getHands()` (`{ left, right }`, item details or `null`; `null` without hands), `getBurner()`,
and `pushUpgrade` / `pullUpgrade`, `pushModule` / `pullModule`, `pushHand` / `pullHand`, `pushBurner` / `pullBurner`,
which move items to and from another inventory device as `pushItems` / `pullItems` do. Only what fits goes in (an
upgrade for turtles or a module, one per slot; a stack of anything a hand can hold into a hand, else
`ERR_TURTLE_CANNOT_HOLD`; fuel or an item that holds energy into the burner). A turtle never changes its own upgrades,
modules or burner (`EPERM` when it calls these on itself), but may fill and empty its own hands; an upgrade whose module
slots hold modules or whose hands hold items stays in (`ERR_TURTLE_SLOTS_IN_USE`).

```ts
import peripheral from 'peripheral';

let [other] = peripheral.find('turtle');
let [chest] = peripheral.find('minecraft:chest');
other.pullModule(chest.id, 0);   // a modem from the chest's first slot into the first free module slot
```

## See also

`peripherals`, `monitor`, `mount`, `eject`.
