# turtle

A turtle's body (only on turtles): `import turtle from 'turtle'`. Moves block until done and return
`{ success, reason? }`.

- Moving: `forward()`, `back()`, `up()`, `down()`, `turnLeft()`, `turnRight()`.
- The world: `dig()`, `place()`, `attack()`, `detect()`, `inspect()`, `compare()`, each with `Up` / `Down` variants.
- Inventory: `select(slot)`, `getSelectedSlot()`, `getItemCount(slot)`, `getItemDetail(slot)`, `transferTo(slot)`,
  `drop()`, `suck()`.
- Upgrades: `equipLeft()`, `equipRight()`, `getEquippedLeft()`, `getEquippedRight()`.
- Facing: `getFacing()` is the direction the turtle faces as a vector (north is `{ x: 0, y: 0, z: -1 }`). It needs a
  compass or a wireless modem equipped and throws an error with code `ERR_NO_COMPASS` otherwise.
- Energy: `getEnergy()`, `getEnergyCapacity()`, `refuel(count?)`, `isEnergyNeeded()`, and the helpers
  `absorbUntil`, `transferUntil`, `chargeToFull`, `drainEmpty`.

`require('turtle/promises')` returns promises instead of blocking.

## See also

`go`, `turn`, `tunnel`, `excavate`, `refuel`, `craft`, `equip`, `unequip`.
