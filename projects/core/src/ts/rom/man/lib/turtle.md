# turtle

A turtle's body (only on turtles): `import turtle from 'turtle'`. Actions block until done. A turtle digs, uses and
attacks with the items in its two hands (see "Hands"). Its inventory has 9 slots on a normal turtle, 16 on an
advanced one and 25 on a netherite one (`getInventorySize()`); they count from 0 (from 1 in Lua), as every slot does.

An action has three outcomes. When there is nothing to do, it returns a value: `dig()`, `attack()` and `use()`
return `false` (and `true` when they did something), `drop()`, `suck()` and `transferTo()` the number of
items moved (`0`), `inspect()` and `inspectEntity()` `null`. When the world refuses an action, it throws an `Error` whose `code` says why
and whose message is the reason ("Movement obstructed"):

| Code | Why |
|---|---|
| `ERR_TURTLE_OBSTRUCTED` | Something is in the way (a move, a block to place) |
| `ERR_TURTLE_NO_FUEL` | No fuel to move |
| `ERR_TURTLE_WORLD_LIMIT` | Too high or low, out of the loaded world, the world border |
| `ERR_TURTLE_PROTECTED` | A protected block or area |
| `ERR_TURTLE_UNBREAKABLE` | A block that cannot be broken (bedrock) |
| `ERR_TURTLE_TOOL` | An item that cannot do it: no tool that harvests the block, food or drink to use |
| `ERR_TURTLE_NO_HANDS` | The turtle has no hands (no mechanical hand upgrade) |
| `ERR_TURTLE_CANNOT_HOLD` | An item a hand cannot hold: one that needs aiming |
| `ERR_TURTLE_NO_SPACE` | No room for the items |
| `ERR_TURTLE_NO_RECIPE` | No recipe matches the crafting grid (`craft`) |
| `ERR_TURTLE_NO_CRAFTING` | The turtle has no crafting grid (no crafting upgrade) |
| `ERR_TURTLE_NOT_FUEL` | Nothing to burn, or items that neither burn nor hold energy (the burner) |
| `ERR_TURTLE_NOT_MODULE` | No item selected, or it is no module (`equipModule`) |
| `ERR_TURTLE_INTERRUPTED` | A dig stopped: the turtle moved, the block or the item in the hand changed |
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

- Modules: a turtle has module slots (two on every tier; an upgrade may add more). `equipModule(slot?)` plugs the
  selected item in (a modem, a speaker, a compass, or an item that holds items, fluids or energy)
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
then: the turtle still stores energy and uses it for everything else (charging energy tools in its hands, exchanging it with other blocks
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

## Hands

A turtle has two hands once the mechanical hand (iron ingots around a piston, a lever below) is in one of its upgrade
slots; `hasHands()` tells. Without them `dig()`, `use()` and `attack()` throw `ERR_TURTLE_NO_HANDS`. The upgrade goes
in through the turtle's screen, by crafting it next to the turtle or from another computer (the `turtle` device), and
stays in while its hands hold anything.

A hand holds a stack of anything but items one aims with (bows, crossbows, tridents, anything thrown or shot, and the
item tag `cc_polyglot:turtle_hand_cannot_hold`): "A hand cannot hold this item" (`ERR_TURTLE_CANNOT_HOLD`).
`equip(hand, slot?)` swaps the stack in the selected slot (or `slot`) with the hand's and returns the details of what
the hand now holds, `unequip(hand)` takes the stack out into the selected slot (or the next one with room),
`getHand(hand)` returns its details (`null` when empty). The `equip` and `unequip` programs do the same from the shell
(`equip right 0`). The right hand is the main hand, the left the other hand. The turtle is named after the tool in its
left hand, else in its right ("Mining Turtle"), else "Handy Turtle".

Every action takes a hand, `'left'` or `'right'`; without one the turtle picks it:

- `dig(hand?, options?)` is a left click, by default with the hand that breaks the block fastest and keeps its drops
  (the right one on a tie). It breaks only what the item harvests: dirt with an empty hand, stone with a pickaxe, not
  obsidian with an iron pickaxe ("Cannot break block with this item", `ERR_TURTLE_TOOL`). `{ force: true }` breaks
  anything a player could break by hand, without its drops when the item does not harvest it (glass with an empty
  hand).
- `attack(hand?)` hits the entity in front with the right hand, or the left when only it holds something, with the
  item's attack damage. Shears hit too; `use()` shears.
- `use(hand?, options?)` is a right click, with the right hand and then the left: on an entity in front first (shear a
  sheep, milk a cow, saddle a pig), then on the block in front, or the one behind it when the space in front is empty
  (press a button, flip a lever, open a door, till dirt, strip a log, place a block against it, fill a bucket from
  water, brush suspicious sand), then into the empty space in front (place a block there, pour a bucket), then into
  the air. An empty hand uses the block itself. As in a player's hand the item in the hand changes (a bucket fills),
  and what else an action gives goes into the inventory, else onto the ground.
- `options.sneak` clicks while sneaking: the block's own interaction is skipped, so the item is used on it (place a
  block against a chest instead of opening it).
- `options.ticks` (1 to 200) is how long the item is held in use, in real ticks; the call returns when the hand lets
  go. The default is what the item needs: a brush brushes until the block is done, a shield, spyglass or goat horn is
  held for 1 tick, anything else for its use time. The inventory stays as it is meanwhile.
- `options.text` writes a sign the use places (lines split at `\n`, at most four of 15 characters), `options.look`
  uses the item as if the turtle looked another way (a vector: a furnace faces back at the turtle, stairs face away,
  a standing sign turns in 16 steps).
- The hand does not eat or drink ("Cannot eat or drink"), does not use beds or respawn anchors (the block tag
  `cc_polyglot:turtle_hand_cannot_use`; "Cannot use this block"), and a block that opens a screen (a chest, a
  furnace) does nothing.

```ts
import turtle from 'turtle';

turtle.equip('right', 0);                      // a bucket into the right hand
turtle.use();                                  // fill it from the water in front
turtle.equip('right', 1);                      // a block (the water bucket goes into slot 1)
turtle.use('right', { sneak: true });          // place it against the chest behind the empty space in front
turtle.equip('left', 2);                       // a brush, with suspicious sand in front
turtle.use('left');                            // brush until it is done
turtle.unequip('left');
turtle.dig('left', { force: true });           // break the glass in front by hand, without drops
```

## Tools

Any item in a hand is a tool for what it does in a player's hand: pickaxes, axes, shovels, hoes and swords of every
tier, shears (leaves, cobwebs, vines, grass and wool as themselves), the mace, other mods' drills. Enchantments work
as in a player's hand: Silk Touch, Fortune, Looting, Sharpness, Smite, Bane of Arthropods, Fire Aspect, Knockback,
Unbreaking and Mending. Mending repairs the item with the experience its digging or attacking drops; what it does not
need stays in the world. Sweeping Edge and curses have no effect.

A tool that holds energy is charged from the turtle's energy before every dig, attack and use and on every tick of a
dig, up to its capacity or `tool_charge` FE in the `turtle` section of `cc_polyglot-server.toml` (10 000 by default; 0
never charges), whichever is less; every FE is taken from the turtle, also on servers where turtles need no fuel.

`isMiningTool(hand)` tells whether the item in a hand digs what a pickaxe digs: a pickaxe, a tool in
`c:tools/mining_tool`, or one that harvests stone; `isMiningTool(slot)` asks the same of the item in an inventory slot
(from 0). `isTool(hand | slot)` whether it is a tool at all. `excavate` and `stripmine` look for a pickaxe with it.

## Crafting

The crafting upgrade (a crafting table in an upgrade slot) gives the turtle a 3 × 3 crafting grid of its own. Its nine
slots count row by row from 0 (from 1 in Lua): 0 to 2 are the top row. `toGrid(gridSlot, count?)` moves items from
the selected slot into the grid, `fromGrid(gridSlot, count?)` back into the selected slot (or the next with room),
`clearGrid()` empties it into the inventory, and `getGrid()` lists what it holds. `craft(count?)` crafts with the grid
as a crafting table would: every craft uses one item of each filled slot, what a recipe leaves (an empty bucket) stays
in the grid, and the results go into the inventory. The upgrade cannot be taken out while the grid holds items. Players
reach the same grid on the "Crafting" page of the turtle's screen, which shows the result as a crafting table does.

```ts
import turtle from 'turtle';

// Sticks: planks in the selected slot, one into the middle and one below it.
turtle.toGrid(4, 1);
turtle.toGrid(7, 1);
turtle.craft();
```

The `craft` program keeps a pattern in the grid: it refills the filled slots from the inventory and crafts, leaving one
item in every slot (see `man craft`).

## Digging takes time

A turtle breaks a block as a player would with the same tool, but 4/3 as fast (in 3/4 of the player's time): a diamond
pickaxe breaks stone in 5 ticks, deepslate in 9 and obsidian in 141, a wooden pickaxe stone in 17. Efficiency makes it
faster; Haste and being under water do not matter. Players see the block crack meanwhile. `dig()` returns once the block is broken; it fails with "The block changed" when something
else breaks or replaces the block, and "The item changed" when the item leaves the hand in between. A program that ends
(or is killed) stops its dig at once, and the block heals. A server sets the pace with `dig_speed` in the `turtle`
section of `cc_polyglot-server.toml` (percent; 0 breaks every block at once).

## Tool durability

By default plain items never wear out, enchanted ones do. A server can change that with `tool_durability` in the
`[turtle]` section of `cc_polyglot-server.toml` (`never`, `when_enchanted` (the default), `always`). An item that wears
loses durability as in a player's hand, and one that breaks is gone from its hand and queues `turtle_tool_broken` with
the hand (`'left'` / `'right'`) and the item id:

```ts
import system from 'system';

system.on('turtle_tool_broken', (hand, item) => console.log(`The tool in the ${hand} hand (${item}) broke`));
```

## See also

`go`, `turn`, `tunnel`, `excavate`, `refuel`, `energy`, `craft`, `equip`, `unequip`.
