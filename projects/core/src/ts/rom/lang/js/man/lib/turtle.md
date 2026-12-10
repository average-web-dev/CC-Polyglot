# turtle

A turtle's body (only on turtles): `import turtle from 'turtle'`. Moves block until done and return
`{ success, reason? }`.

- Moving: `forward()`, `back()`, `up()`, `down()`, `turnLeft()`, `turnRight()`.
- The world: `dig()`, `place()`, `attack()`, `detect()`, `inspect()`, `compare()`, each with `Up` / `Down` variants.
- Inventory: `select(slot)`, `getSelectedSlot()`, `getItemCount(slot)`, `getItemDetail(slot)`, `transferTo(slot)`,
  `drop()`, `suck()`.
- Upgrades: `equipLeft()`, `equipRight()`, `getEquippedLeft()`, `getEquippedRight()`. An equipped shulker box is
  extra storage, the `turtle_storage` device (see `man peripheral`).
- Facing: `getFacing()` is the direction the turtle faces as a vector (north is `{ x: 0, y: 0, z: -1 }`). It needs a
  compass or a wireless modem equipped and throws an error with code `ERR_NO_COMPASS` otherwise.
- Energy: `getEnergy()`, `getEnergyCapacity()`, `refuel(count?)`, `isEnergyNeeded()`, and the helpers
  `absorbUntil`, `transferUntil`, `chargeToFull`, `drainEmpty`.

`require('turtle/promises')` returns promises instead of blocking.

## Tool durability

Equipped tools do not wear out by default. A server can change that with `tool_durability` in the `[turtle]`
section of `cc_polyglot-server.toml` (`never`, `when_enchanted`, `always`); a tool upgrade defined by a datapack may set
its own `consumeDurability`. Then digging and attacking wear the tool as in a player's hand, `getEquippedLeft()` /
`getEquippedRight()` report `damage` and `maxDamage`, and a tool that breaks is removed from the turtle and queues
`turtle_tool_broken` with the side (`'left'` / `'right'`) and the tool's item id:

```ts
import system from 'system';

system.on('turtle_tool_broken', (side, item) => console.log(`The ${side} tool (${item}) broke`));
```

## See also

`go`, `turn`, `tunnel`, `excavate`, `refuel`, `craft`, `equip`, `unequip`.
