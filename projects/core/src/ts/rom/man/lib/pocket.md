# pocket

A pocket computer's upgrades (only on pocket computers): `import pocket from 'pocket'`. A pocket computer has two
upgrade slots, `top` and `bottom`, each with its device on that side (`peripheral.wrap('top')`); the bottom slot is
temporary, until upgrade slots are reworked (#97). `equip(side?)` puts the first other upgrade from the player's
inventory into a slot (`top` if left out) and returns `true`, `unequip(side?)` takes it off and returns `false` if there
was none. Both throw an error with code `ERR_POCKET_NO_PLAYER` when no player holds the pocket computer; `equip()`
throws `ERR_POCKET_UPGRADE` when the player carries no upgrade it can use.

`getFacing()` tells which way the pocket computer faces, the way its holder looks: `{ x, y, z }` is the nearest of
north, south, east and west as a vector (as `turtle.getFacing()`), `yaw` and `pitch` the exact angles in degrees as
the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90 is up). It needs a compass or a
wireless modem in one of its slots and throws an error with code `ERR_NO_COMPASS` otherwise.

With a compass (or recovery compass) equipped, `peripheral.find('compass')[0].getTarget()` gives the direction its
needle points (see `man peripheral`).

### The charger

The charger upgrade (a lightning rod for now) is the `charger` device: it charges the carrying player's items by slot
(`chargePlayerItem(slot, limit?)`, `dischargePlayerItem`; 0–8 the hotbar, 9–35 the rest, 36–39 the armour, 40 the
offhand), or those in their hands every tick after `setAutoCharge(true)`. It stores no energy: it draws on an energy
item equipped in the other slot, and throws `ERR_NO_ENERGY` without one, `EPERM` when the server's
`pocket.player_access` is `off`.

## See also

`equip`, `unequip`, `turtle`, `peripheral`.
