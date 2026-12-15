# turtle

A turtle's body (only on turtles): `import turtle from 'turtle'`. Actions block until done. Its 16 inventory slots
count from 0 to 15 (from 1 in Lua), as every slot does.

An action has three outcomes. When there is nothing to do, it returns a value: `dig()`, `attack()`, `use()` and
`place()` return `false` (and `true` when they did something), `drop()`, `suck()` and `transferTo()` the number of
items moved (`0`), `inspect()` and `inspectEntity()` `null`. When the world refuses an action, it throws an `Error` whose `code` says why
and whose message is the reason ("Movement obstructed"):

| Code | Why |
|---|---|
| `ERR_TURTLE_OBSTRUCTED` | Something is in the way (a move, a block to place) |
| `ERR_TURTLE_NO_FUEL` | No fuel to move |
| `ERR_TURTLE_WORLD_LIMIT` | Too high or low, out of the loaded world, the world border |
| `ERR_TURTLE_PROTECTED` | A protected block or area |
| `ERR_TURTLE_UNBREAKABLE` | A block that cannot be broken (bedrock) |
| `ERR_TURTLE_TOOL` | No tool, or a tool or item that cannot do it |
| `ERR_TURTLE_NO_SPACE` | No room for the items |
| `ERR_TURTLE_NO_RECIPE` | No recipe (`craft`) |
| `ERR_TURTLE_NOT_FUEL` | Nothing to burn, or items that neither burn nor hold energy (the burner) |
| `ERR_TURTLE_NOT_MODULE` | No item selected, or it is no module (`equipModule`) |
| `ERR_TURTLE_INTERRUPTED` | A dig stopped: the turtle moved, the block or the tool changed |
| `ERR_TURTLE_BUSY` | More than 16 commands are waiting, or the burner is burning or fed by a tank |

A program that does not catch the error stops with it. Catch only what the program can handle:

```js
try {
    turtle.forward();
} catch (e) {
    if (e.code !== 'ERR_TURTLE_OBSTRUCTED') throw e;
    turtle.attack();
}
```

The native functions are listed under "Functions" below. What they leave unsaid:

- `dig()` only breaks blocks; `use()` is the tool's right click (a hoe tills, a shovel makes a path, an axe strips a
  log).
- Modules: a turtle has module slots (two on every tier; an upgrade may add more). `equipModule(slot?)` plugs the
  selected item in (a modem, a speaker, a compass, a crafting table, or an item that holds items, fluids or energy)
  and returns its device name, `unequipModule(name | slot)` takes it out, `getModules()` lists them. A module's device
  is on no side: `'left'` and `'right'` are always the blocks beside the turtle. The `equip` and `unequip` programs do
  the same from the shell; crafting an item next to a turtle, the turtle's screen and another computer (the `turtle`
  device, see `man peripheral`) put modules in too.
- A module that holds items, fluids or energy (a shulker box, a tank, a battery) is a `turtle_module` device (see
  `man peripheral`). Pipes and pumps next to the turtle reach a tank module through its sides, each
  side at the fill and drain rate the tank's device sets (`setFillRate`, `setDrainRate`; by default every side fills
  and none drains), and a bucket fills or empties it with a right click on the turtle.
- A battery module (a module that holds energy, not a tool) is part of the turtle: `getEnergy()`,
  `getEnergyCapacity()`, `getMaxChargeRate()` and `getMaxDischargeRate()` are the sums of the turtle's own store and
  its batteries', and energy is shared out by capacity, so all keep the same fill ratio. A battery's rate is what its
  item shows: one that takes everything it has room for (or gives everything it holds) shows none and counts with the
  turtle's own rate. Each side's charge and discharge rate (`setChargeRate`, `setDischargeRate`) caps that side.
- `getFacing()` needs a compass or a wireless modem as a module and throws an error with code `ERR_NO_COMPASS`
  otherwise.
- The module adds the energy helpers `absorbUntil`, `transferUntil`, `chargeToFull` and `drainEmpty`.

`isEnergyNeeded()` is false when the server lets turtles move without fuel (`need_fuel = false`). Only moving is free
then: the turtle still stores energy and uses it for everything else (charging tools, exchanging it with other blocks
and modules), and `getEnergy()` is always a number.

Fuel burns in the burner, a slot of its own outside the inventory (hoppers and pipes never reach it). Nothing burns by
itself: `fillBurner(count?)` moves items from the selected slot into it, `burn()` lights one item and returns the
energy it will give, which then comes in over its burn time at the burn rate (50 FE per tick for a turtle, 100 for an
advanced one; a coal: 8,000 FE over 160 ticks). The flame pauses while the turtle is full, and `burn()` fails with
`ERR_TURTLE_BUSY` while it burns. Items burn as a furnace burns them, so other mods' fuels work: what an item leaves
(an empty bucket, or the item itself for a fuel that is not used up) stays in the burner, and `emptyBurner(count?)`
takes items back into the selected slot. `getBurner()` describes the burner (item, flame, energy and ticks left,
rate, mode). An item that holds energy in the burner is charged from the turtle or discharged into it as
`setBurnerMode('charge' | 'discharge' | 'off')` says (off at first). The events `turtle_burner` (something was put
in) and `turtle_burnt` (fuel, energy, source: a flame went out) follow it. A tank module burns lava in the same
burner (`man peripheral`). With the OS setting `turtle.autoBurn` on, the `auto-burn` service lights the burner's fuel
whenever it is idle (`turtle.autoBurnBelow`: only below that energy level in FE; by default the capacity).

`require('turtle/promises')` returns promises instead of blocking; a failure rejects the promise.

## Tools

Every vanilla pickaxe, axe, shovel, hoe and sword (wooden to netherite) and shears can be equipped, enchanted or
not. A tool of too low a tier does not dig what it could not harvest (an iron pickaxe and obsidian: "Cannot break
block with this tool"), and neither does a tool that is wrong for the block (an axe and stone). Shears harvest leaves,
cobwebs, vines, grass and wool as themselves, and attacking with them shears a sheep, a mooshroom, a snow golem or a
bogged instead of hurting it.

Other tools are equipped too: any item with the `minecraft:tool` component or in the `c:tools` tag, such as another
mod's drill or the mace (not those in the item tag `cc_polyglot:turtle_tool_excluded`). Such a turtle is named after
its tool ("Mace Turtle"; "Tooled Turtle" for a long name). It digs, attacks and uses like the built-in tools; `use()`
right-clicks the block in front with it (to switch a tool's mode, sneak with the mechanical hand instead). A tool
that holds energy is charged from the turtle's energy before every dig, attack and use and on every tick of a dig, up
to its capacity or `tool_charge` FE in the `turtle` section of `cc_polyglot-server.toml` (10 000 by default; 0 never
charges), whichever is less; every FE is taken from the turtle, also on servers where turtles need no fuel. A tool
that holds items, fluids or energy (an energy drill, a tool with a pouch or a tank) can also be a module, a
`turtle_module` device with the methods of what it holds (`getEnergy()`, `pushItems()`, …); other tools are no device.

`isMiningTool(side)` tells whether the tool on a side digs what a pickaxe digs: a pickaxe, a tool in
`c:tools/mining_tool`, or one that harvests stone; `isMiningTool(slot)` asks the same of the item in an inventory slot
(0–15). `excavate` and `stripmine` find their tool with it.

Bows, crossbows, tridents, fishing rods and shields (and what other mods put in their `c:tools` sub-tags) are not
equipped as tools, as a turtle neither aims nor blocks. Such an item that holds items, fluids or energy is a module
instead.

Enchantments work as in a player's hand: Silk Touch, Fortune, Looting, Sharpness, Smite, Bane of Arthropods, Fire
Aspect, Knockback, Unbreaking and Mending. Mending repairs the tool with the experience its digging or attacking
drops; what it does not need stays in the world. Sweeping Edge and curses have no effect.

## Digging takes time

A turtle breaks a block as a player would with the same tool, but 4/3 as fast (in 3/4 of the player's time): a diamond
pickaxe breaks stone in 5 ticks, deepslate in 9 and obsidian in 141, a wooden pickaxe stone in 17. Efficiency makes it
faster; Haste and being under water do not matter. Players see the block crack meanwhile. `dig()` returns once the block is broken; it fails with "The block changed" when something
else breaks or replaces the block, and "The item changed" when the tool is unequipped in between. A program that ends
(or is killed) stops its dig at once, and the block heals. A server sets the pace with `dig_speed` in the `turtle`
section of `cc_polyglot-server.toml` (percent; 0 breaks every block at once).

## Mechanical hand

The mechanical hand (iron ingots around a piston, a lever below; "Handy Turtle") acts with the item in the selected
slot, as a player's hand does. Pair it with a tool on the other side, and pass the side when both could act
(`turtle.use('left')`).

- `use(side?, options?)` is a right click: on an entity in front first (shear a sheep, milk a cow, saddle a pig), then
  on the block in front, or the one behind it when the space in front is empty (press a button, flip a lever, open a
  door, place a block against it, fill a bucket from water, brush suspicious sand), then into the air. An empty hand
  uses the block itself. What the item leaves (a filled or empty bucket) goes back into the
  selected slot, else into the inventory, else onto the ground.
- `options.sneak` clicks while sneaking: the block's own interaction is skipped, so the item is used on it (place a
  block against a chest instead of opening it).
- `options.ticks` (1 to 200) is how long the item is held in use, in real ticks; the call returns when the hand lets
  go. The default is what the item needs: a brush brushes until the block is done, a shield, spyglass or goat horn is
  held for 1 tick, anything else for its use time. The inventory stays as it is meanwhile.
- `dig()` breaks the block in front with the item, as a left click does and as long as it takes (see "Digging takes
  time"), but only when the item harvests it: dirt with an empty hand, stone with a pickaxe ("Cannot break block with
  this item" otherwise). `dig(side, { force: true })` breaks anything a player could break by hand, without its drops
  when the item does not harvest it (stone with an empty hand); only the hand digs by force. `attack()` hits with the
  item's attack damage. Fortune, Silk Touch, Looting and the other enchantments of the item work.
- The item wears as in a player's hand, always: `tool_durability` is about equipped tools only.
- The hand refuses items one aims with ("Cannot aim with this item": bows, crossbows, tridents, anything thrown or
  shot, and the item tag `cc_polyglot:turtle_hand_cannot_use`, which holds ender pearls and fishing rods), does not
  eat or drink ("Cannot eat or drink"), does not use beds or respawn anchors (the block tag
  `cc_polyglot:turtle_hand_cannot_use`; "Cannot use this block"), and a block that opens a screen (a chest, a
  furnace) does nothing.

```ts
import turtle from 'turtle';

turtle.select(0);                              // a bucket
turtle.use();                                  // fill it from the water in front
turtle.select(1);                              // a block
turtle.use('left', { sneak: true });           // place it against the chest behind the empty space in front
turtle.select(2);                              // a brush, with suspicious sand in front
turtle.use();                                  // brush until it is done
turtle.select(3);                              // empty
turtle.dig(undefined, { force: true });        // break the glass in front by hand, without drops
```

## Tool durability

By default plain tools never wear out, enchanted ones do. A server can change that with `tool_durability` in the
`[turtle]` section of `cc_polyglot-server.toml` (`never`, `when_enchanted` (the default), `always`); a tool upgrade
defined by a datapack may set its own `consumeDurability`. A tool that wears loses durability on digging and attacking
as in a player's hand, and a tool that
breaks is removed from the turtle and queues `turtle_tool_broken` with the side (`'left'` / `'right'`) and the tool's
item id:

```ts
import system from 'system';

system.on('turtle_tool_broken', (side, item) => console.log(`The ${side} tool (${item}) broke`));
```

## See also

`go`, `turn`, `tunnel`, `excavate`, `refuel`, `energy`, `craft`, `equip`, `unequip`.
