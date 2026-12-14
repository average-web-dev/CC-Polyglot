<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Changelog

## 0.1.0

The first version of CC: Polyglot under its own name (#76).

- **Own namespace:** the mod id is `cc_polyglot` (Java packages `dev.averagewebdev.ccpolyglot`, Maven group
  `dev.averagewebdev.ccpolyglot`). Every block, item, data pack, network and config id is `cc_polyglot:…`; the command
  is `/ccpolyglot`, the world save folder `cc_polyglot/`, the config files `cc_polyglot-server.toml` /
  `cc_polyglot-client.toml`.
- **Renamed from CC: Rhino:** development builds were called CC: Rhino (mod id `cc_rhino`, after Mozilla Rhino, the
  first JavaScript engine). The mod now runs on GraalJS only and is getting more languages, hence the new name. Worlds
  and configs of `cc_rhino` builds are not migrated.
- **Runs next to CC: Tweaked:** CC: Polyglot shares nothing with CC: Tweaked, so both mods can be installed in one
  instance and both kinds of computer work in one world, with separate files and ids.
- **Converting items:** with both mods installed, the crafting recipes they share (computers, turtles, pocket
  computers, monitors, modems, cables, disk drives, printers, speakers, disks) may give either mod's item. Put an item
  alone into the crafting grid to turn it into the other mod's item. Only unused items convert; the result keeps the
  item's name and colour. Items with state that cannot move between the mods (a computer or disk id, turtle upgrades
  or fuel, pocket upgrades) do not convert.
- **No world migration:** computers, turtles and other blocks placed with earlier builds (which used the
  `computercraft` ids) are not carried over. There is no migration from CC: Tweaked worlds either.
- **The Lua ROM is gone:** the legacy Lua ROM is no longer shipped. The last commit that has it is tagged
  `lua-rom-last`.
- **Treasure disks are removed:** they had no content without the Lua ROM.
- **Native modules are the ROM's (#78):** only the ROM's libraries can `require('internal/…')`; for programs these
  modules do not exist (`MODULE_NOT_FOUND`). Programs use the public modules and the web-standard globals instead,
  e.g. `TextEncoder` / `atob` / `Uint8Array.fromBase64` and `audio/dfpwm` rather than `internal/codec`, and `fetch` /
  `WebSocket` rather than `internal/http`. Nothing but the ROM can be mounted inside `/rom`.
- **Turtle tools (#81):** every vanilla tool tier (wooden to netherite) of pickaxe, axe, shovel, hoe and sword, and
  shears, can be equipped, enchanted or not; enchantments work as in a player's hand (Mending repairs from the
  experience the tool's work drops). A tool only digs what it can harvest: an iron pickaxe no longer breaks obsidian,
  an axe no longer breaks stone ("Cannot break block with this tool"). By default enchanted tools now wear out
  (`turtle.tool_durability = "when_enchanted"`); plain tools still do not.
- **Other mods' tools (#81):** any item with the `minecraft:tool` component or in `c:tools` (another mod's drill, the
  mace) can be equipped as a tool; the turtle keeps the whole item and is named after it ("Mace Turtle"). Items in the
  new tag `cc_polyglot:turtle_tool_excluded` are not: by default bows, crossbows, tridents, fishing rods and shields
  (and the `c:tools` sub-tags for them). A tool that holds energy is charged from the turtle's own energy
  before every dig, attack and use, up to its capacity or `turtle.tool_charge` FE (default 10 000, 0 = never), always
  paid from what the turtle stores. `turtle.isMiningTool(side | slot)` tells whether a side's tool or a slot's item
  digs what a pickaxe digs;
  `excavate` and `stripmine` find their tool with it, so they work with a drill.
- **Item components in the item details (#81):** the detailed information of an item (`getItemDetail(slot, true)`,
  `turtle.getEquippedLeft()` / `Right()`, every inventory's `getItemDetail`) has `components`: what makes the stack
  differ from a plain item of its kind, such as another mod's tool mode, as the component saves it. Components too
  large to show are named in `componentsOmitted`; those in the item component tag `cc_polyglot:hidden_item_components`
  (keys, loot seeds, `minecraft:custom_data`, the data of what an item places) are never shown. Servers can turn it off
  (`item_components`).
- **`turtle.dig` only breaks blocks (#81):** tilling with a hoe, making a path with a shovel and stripping a log with
  an axe moved to the new `turtle.use()` / `useUp()` / `useDown()` (a tool's right click).
  Scripts that tilled with `dig` must call `use`.
- **Digging takes time (#81):** a turtle breaks a block in 3/4 of the time a player with the same tool would need
  (Efficiency counts): a diamond pickaxe breaks stone in 5 ticks and obsidian in 141. A dig no longer waits for the
  8 ticks of the tool's swing, so easy blocks go faster than before. Players see the block crack. A program that ends stops its dig. Servers set the pace with
  `turtle.dig_speed` (percent; 0 = at once, as before).
- **Turtles burn fuel as a furnace does (#99):** `turtle.refuel` asks each item's burn time as a furnace would (on
  NeoForge for smelting), one item at a time, and puts what an item leaves back into its slot, so other mods' fuels
  work, including ones that stay in the slot (such as Blood Magic's Lava Crystal).
- **Without fuel use only moving is free (#81):** with `need_fuel = false` a turtle still stores energy, refuels
  (also the `refuel` program) and exchanges energy with neighbouring blocks and equipped items (`transferEnergy`,
  `absorbEnergy`, the charge and discharge rates, equipped batteries, the tank's `refuel`),
  where it used to move nothing. Energy that leaves a turtle is always taken from what it stores, so a turtle is no
  source of free energy.
- **Fluid and energy storages on both loaders (#81):** blocks with fluids or energy are `fluid_storage` /
  `energy_storage` devices on Fabric too (they were NeoForge only). `energy_storage` gained `pushEnergy` /
  `pullEnergy` and `getEnergyLimits()`, `fluid_storage` gained `getTanks()`, `getCapacity()` and
  `getFluidLimits(fluid?)`; fluids move in any amount of millibuckets.
- **Values between processes are trees (19.3a):** `system.emit` to listeners in other processes, kernel messages
  (`send`) and modem payloads carry a copy of plain data, no object graph. A value with a cycle is refused with a
  `DataCloneError` (modem payloads: an `Error`, as before), a value reached twice arrives as two separate copies, and an
  `undefined` element of an array arrives as `null` (`[1, undefined]` → `[1, null]`, as JSON does); properties holding
  `undefined` are still left out. Listeners in the emitting process still get the same objects.
- **Error classes follow Node (19.3a):** native functions throw a `TypeError` for an argument of the wrong type or
  value ("bad argument …", `fs`'s `ERR_INVALID_ARG_TYPE` / `ERR_INVALID_ARG_VALUE`, an unknown signal) and a
  `RangeError` for a value over a limit (binary data too large, nested too deeply, too many values), where they threw a
  plain `Error` before. Messages and `code`s are unchanged.
- **Argument errors read like Node's (19.3b, #82):** native functions check their arguments against their declared
  parameters and throw Node's errors, with a `code` and the value they got: `The "path" argument must be of type
  string. Received type number (5)` (`ERR_INVALID_ARG_TYPE`), `ERR_INVALID_ARG_VALUE` for a value that is not allowed
  and `ERR_OUT_OF_RANGE` for a number out of range (a `RangeError`), where they said `bad argument #1 (…)` before.
  `fs` now checks its options: a `recursive`, `force`, `withFileTypes` or `throwIfNoEntry` that is not a boolean, an
  `encoding` or `flag` that is not a string, and a `mode` outside 0–7 (`copyFile`, `access`) throw, where they were
  ignored or taken as they were. An unknown encoding is `ERR_INVALID_ARG_VALUE` ("The argument 'encoding' is invalid
  encoding. Received 'utf32'", was `ERR_UNKNOWN_ENCODING`), an unknown write flag "The argument 'flags' is invalid".
  `fs.realpath` / `realpathSync` check their options argument (an encoding or `{ encoding }`).
- **Turtle actions return values or throw (D9, 19.3c):** turtle actions no longer return `{ success, reason? }`. When
  there is nothing to do they return a value: `dig`, `attack`, `use` and `place` `true` or `false`, `drop`, `suck` and
  `transferTo` the number of items moved, `inspect` the block or `null`; moves, turns, `equipLeft` / `equipRight`,
  `refuel` and `craft` return `true`. When the world refuses an action, it throws an `Error` with CC's message and a
  `code` (`ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, `ERR_TURTLE_WORLD_LIMIT`, `ERR_TURTLE_PROTECTED`,
  `ERR_TURTLE_UNBREAKABLE`, `ERR_TURTLE_TOOL`, `ERR_TURTLE_NO_SPACE`, `ERR_TURTLE_NO_RECIPE`, `ERR_TURTLE_NOT_FUEL`,
  `ERR_TURTLE_UPGRADE`, `ERR_TURTLE_INTERRUPTED`, `ERR_TURTLE_BUSY`); the promise forms reject with it. Slots and
  item counts out of range are `ERR_OUT_OF_RANGE` (`RangeError`), also the slots of inventories (`getItemDetail`,
  `getItemLimit`, `pushItems`, `pullItems`), where they said "Slot out of range" before. Addons' turtle commands say
  which outcome they had: `TurtleCommandResult.nothing(reason)` or `failure(code, message)`.
- **Pocket computers and peripherals return values or throw (D9, 19.3c):** the rest of the `{ success, reason? }`
  results are gone too. `pocket.equipBack()` returns `true` and throws `ERR_POCKET_NO_PLAYER` /
  `ERR_POCKET_UPGRADE`, `unequipBack()` returns `false` when there is nothing to unequip. The speaker's `playNote`,
  `playSound` and `playAudio` (and `audio.playNote` / `playSound`) return `false` when they play nothing (too many
  notes, another sound playing, a full buffer); a music disc is `ERR_INVALID_ARG_VALUE`. The printer's `newPage` /
  `endPage` return `true` and throw `ERR_PRINTER_NO_INK`, `ERR_PRINTER_NO_PAPER`, `ERR_PRINTER_FULL` or
  `ERR_PRINTER_NO_PAGE` (also the page methods without a page). The command block's `runCommand` throws
  `ERR_COMMAND_FAILED`, `http.checkURL` `ERR_INVALID_URL`. Addons: `Result` and `InspectResult` are removed from the
  API; actions return `Outcome<T>`.
- **Turtle equipment (#81, #86):** any item that holds items, fluids or energy (a shulker box, the new fluid tank,
  another mod's battery or tank, also from a stack: the turtle takes one) can be equipped on a turtle. It is a `turtle_equipment` device
  with the `inventory`, `fluid_storage` and `energy_storage` methods for what it holds, plus methods for the turtle:
  `pushItemsToTurtle` / `pullItemsFromTurtle`, and the tank's `pump*` /
  `pour*` / `fill` / `drain` / `refuel`. The equipped item is kept whole, so a box, tank or battery keeps what it holds
  when it is unequipped, crafted onto a turtle or the turtle is broken. The `turtle_storage` device of the shulker
  boxes is gone: scripts use `turtle_equipment` and the new method names (`pushItems` → `pushItemsToTurtle`,
  `pullItems` → `pullItemsFromTurtle`). Turtles of earlier builds keep their boxes. `refuel --tank` burns lava from
  a tank. The item tag
  `cc_polyglot:turtle_equipment_excluded` excludes items (buckets). The turtle is named after its item ("White Shulker
  Box Turtle"), and a block item is drawn as a small block at its side.
- **Batteries are part of the turtle (#133):** an equipped item with energy (not an energy tool) adds its energy,
  capacity and charge rates to the turtle's: `turtle.getEnergy()` and the rest are the sums, energy is shared out by
  capacity so the turtle and its batteries keep one fill ratio, and the turtle evens them out every tick. A battery is
  as fast as its item; one that shows no rate counts with the turtle's. A turtle item counts its batteries too. A
  pocket computer's energy is the sum of its batteries (`pocket.getEnergy()`, `getEnergyCapacity()`), which its charger
  draws from.
- **Upgrade slots and attributes (#97, first part):** a turtle has attributes (energy capacity, charge, discharge
  and burn rates, the energy per move, the ticks a move, a turn or another action takes), each starting from a server
  option per tier (new: `normal_` / `advanced_energy_per_move`, replacing `energy_per_movement`, and
  `normal_` / `advanced_move_ticks`, `_turn_ticks`, `_action_ticks`). Upgrades in its upgrade slots (one on a normal
  turtle, four on an advanced one) change them with Minecraft's attribute operations; which item is an upgrade and
  what it does is data (`data/<namespace>/cc_polyglot/upgrade/`). A turtle keeps its upgrades when it is broken. Players
  cannot reach the slots yet.
- **Placeable fluid tank (#81):** the fluid tank is also a block: glass in a copper frame that shows how full it is. It
  keeps its fluid when it is broken (with any tool or none) and placed again, by a player or a turtle, takes and gives
  fluids on every side (a `fluid_storage` device, pipes of other mods), fills and empties buckets, and gives a
  comparator 0 when empty, else 1 to 15 with the fill.
- **Mechanical hand (#81):** a new turtle upgrade (iron ingots around a piston, a lever below; "Handy Turtle") that
  acts with the item in the selected slot as a player's hand does. `turtle.use(side?, { sneak?, ticks? })` is a right
  click on an entity, a block or the air: press buttons, flip levers, open doors, fill buckets, shear sheep, brush
  suspicious sand; an item used over time (a brush, a shield) is held over real ticks; `sneak` uses the item on a
  block instead of the block itself. `dig` and `attack` break and hit with the item (a block only when the item
  harvests it, or anything a player could break by hand with `dig(side, { force: true })`, without drops), and the
  item wears as in a player's hand. The hand refuses items one aims with (bows, crossbows, tridents, anything thrown
  or shot; item tag `cc_polyglot:turtle_hand_cannot_use`), does not eat or drink, and does not use beds or respawn
  anchors (block tag `cc_polyglot:turtle_hand_cannot_use`).
