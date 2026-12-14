# pocket

A pocket computer's upgrades, its target and action keys (only on pocket computers): `import pocket from 'pocket'`. A pocket computer has two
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

### What the player looks at

`inspect()` describes the block or entity under the crosshair of the player carrying the pocket computer, within their
reach, as they see it (other players are looked through): `{ kind: 'block', face, distance, block }` with the block's
details and the side looked at, `{ kind: 'entity', distance, entity }`, or `null` when nothing is in reach. There are
no coordinates; `distance` is in blocks from the player's eyes. It works from anywhere in the inventory and throws
`ERR_POCKET_NO_PLAYER` on a lectern or when dropped.

An equipped tank (`pocket_equipment` with `fluid_storage`) pumps and pours there as a bucket in the player's hand
would: `pump(limit?)` from a tank, cauldron or source block, `pour(limit?, fluid?)` into a tank or as a source block.
The player does it themself (their protection and game mode apply), with the pocket computer in their main hand or
offhand. Errors: `ERR_POCKET_NOT_HELD`, `ERR_POCKET_NO_SPACE`, `ERR_POCKET_PROTECTED`, `ERR_POCKET_OBSTRUCTED`.

### The charger

The charger upgrade (a lightning rod for now) is the `charger` device: it charges the carrying player's items by slot
(`chargePlayerItem(slot, limit?)`, `dischargePlayerItem`; 0–8 the hotbar, 9–35 the rest, 36–39 the armour, 40 the
offhand), or those in their hands every tick after `setAutoCharge(true)`. It stores no energy: it draws on an energy
item equipped in the other slot, and throws `ERR_NO_ENERGY` without one, `EPERM` when the server's
`pocket.player_access` is `off`.

### Action keys

The game's controls have four keys "Pocket Action 1" to "4" (category CC: Polyglot, unbound until the player binds
them). `registerAction(action, label, { fallback? })` takes one for the calling process: when the player holding the
pocket computer presses the key, the computer gets the event `pocket_action` with the action and the label
(`system.on('pocket_action', (action, label) => …)`). The process holds it until `unregisterAction(action)`, until it
ends or until the computer reboots; registering again changes the label. A held action throws `EBUSY`, unless the
holder registered it as a fallback: a normal registration then takes the key, and the fallback has it again once that
one is gone. `unregisterAction` returns `false` if nobody held the action and throws `EPERM` if another process does.
`getActions()` lists the registrations (`action`, `label`, `fallback`, `pid`, `active`).

The service `pocket-inventory` holds action 1 as a fallback ("Open inventory") while a shulker box is equipped, and
opens it on the player's screen: `openInventory()` of the box's `pocket_equipment` device. The pocket computer cannot be
moved while the box is open.

```ts
import pocket from 'pocket';
import system from 'system';

pocket.registerAction(1, 'Toggle the lights');
system.on('pocket_action', (action) => {
    if (action === 1) console.log('Lights!');
});
```

## See also

`equip`, `unequip`, `turtle`, `peripheral`.
