# turtle

A turtle's body (only on turtles): `import turtle from 'turtle'`. Moves block until done and return
`{ success, reason? }`.

- Moving: `forward()`, `back()`, `up()`, `down()`, `turnLeft()`, `turnRight()`.
- The world: `dig()`, `use()`, `place()`, `attack()`, `detect()`, `inspect()`, `compare()`, each with `Up` / `Down`
  variants. `dig()` only breaks blocks; `use()` is the tool's right click (a hoe tills, a shovel makes a path, an axe
  strips a log).
- Inventory: `select(slot)`, `getSelectedSlot()`, `getItemCount(slot)`, `getItemDetail(slot)`, `transferTo(slot)`,
  `drop()`, `suck()`.
- Upgrades: `equipLeft()`, `equipRight()`, `getEquippedLeft()`, `getEquippedRight()`. An equipped item that holds
  items, fluids or energy (a shulker box, a tank, a battery) is a `turtle_equipment` device (see `man peripheral`).
- Facing: `getFacing()` is the direction the turtle faces as a vector (north is `{ x: 0, y: 0, z: -1 }`). It needs a
  compass or a wireless modem equipped and throws an error with code `ERR_NO_COMPASS` otherwise.
- Energy: `getEnergy()`, `getEnergyCapacity()`, `refuel(count?)`, `isEnergyNeeded()`, and the helpers
  `absorbUntil`, `transferUntil`, `chargeToFull`, `drainEmpty`.

`refuel` burns items as a furnace does, one at a time, so other mods' fuels work: what an item leaves (an empty
bucket, or the item itself for a fuel that is not used up) goes back into its slot.

`require('turtle/promises')` returns promises instead of blocking.

## Tools

Every vanilla pickaxe, axe, shovel, hoe and sword (wooden to netherite) and shears can be equipped, enchanted or
not. A tool of too low a tier does not dig what it could not harvest (an iron pickaxe and obsidian: "Cannot break
block with this tool"), and neither does a tool that is wrong for the block (an axe and stone). Shears harvest leaves,
cobwebs, vines, grass and wool as themselves, and attacking with them shears a sheep, a mooshroom, a snow golem or a
bogged instead of hurting it.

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

## Tool durability

By default plain tools never wear out, enchanted ones do. A server can change that with `tool_durability` in the
`[turtle]` section of `cc_polyglot-server.toml` (`never`, `when_enchanted` (the default), `always`); a tool upgrade
defined by a datapack may set its own `consumeDurability`. A tool that wears loses durability on digging and attacking
as in a player's hand, `getEquippedLeft()` / `getEquippedRight()` report `damage` and `maxDamage`, and a tool that
breaks is removed from the turtle and queues `turtle_tool_broken` with the side (`'left'` / `'right'`) and the tool's
item id:

```ts
import system from 'system';

system.on('turtle_tool_broken', (side, item) => console.log(`The ${side} tool (${item}) broke`));
```

## See also

`go`, `turn`, `tunnel`, `excavate`, `refuel`, `craft`, `equip`, `unequip`.
