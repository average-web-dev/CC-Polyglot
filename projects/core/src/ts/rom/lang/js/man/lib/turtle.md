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
drops; what it does not need stays in the world. Efficiency (a turtle digs a block per command anyway), Sweeping Edge
and curses have no effect.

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
