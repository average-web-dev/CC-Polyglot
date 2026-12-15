# pocket

A pocket computer's modules and action keys (only on pocket computers): `import pocket from 'pocket'`. A pocket
computer has two numbered module slots (more with an upgrade that adds some). A module is a device it plugs in itself:
a wireless modem, a speaker, a compass, or any item that holds items, fluids or energy (a shulker box, a tank, a
battery). Its device is on no side: wrap it by its name. `equipModule(slot?)` plugs in the first module from the
player's inventory (from the selected slot on, then the offhand) into that slot or the first free one, and returns its
device name; a module already in the slot goes back into the inventory. `unequipModule(name | slot)` takes one out and
returns `false` if there was none; `getModules()` lists them (`slot`, `name`, `item`). They throw an error with code
`ERR_POCKET_NO_PLAYER` when no player holds the pocket computer; `equipModule()` throws `ERR_POCKET_NOT_MODULE` when
the player carries no module and `ERR_POCKET_NO_SPACE` when there is no such slot or no free one.

Upgrades (the player upgrade, the charger) change what the pocket computer can do; only the player puts them in, in
the pocket computer's screen or by crafting.

`getFacing()` tells which way the pocket computer faces, the way its holder looks: `{ x, y, z }` is the nearest of
north, south, east and west as a vector (as `turtle.getFacing()`), `yaw` and `pitch` the exact angles in degrees as
the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90 is up). It needs a compass or a
wireless modem among its modules and throws an error with code `ERR_NO_COMPASS` otherwise.

With a compass (or recovery compass) as a module, `peripheral.find('compass')[0].getTarget()` gives the direction its
needle points (see `man peripheral`).

### What the player looks at

The player carrying the pocket computer, what they look at (`player.inspect()`) and acting as them are the `player`
module (see `man player`). A tank module (`pocket_module` with `fluid_storage`) pumps and pours at that target as
a bucket in the player's hand would: `pump(limit?)` from a tank, cauldron or source block, `pour(limit?, fluid?)` into a tank or as a source block.
The player does it themself (their protection and game mode apply), with the pocket computer in their main hand or
offhand. Errors: `ERR_POCKET_NOT_HELD`, `ERR_POCKET_NO_SPACE`, `ERR_POCKET_PROTECTED`, `ERR_POCKET_OBSTRUCTED`.

### The charger

The charger upgrade (the pocket charger) lets the `player` module charge the carrying player's items by slot
(`player.chargeItem(slot, limit?)`, `dischargeItem`), or those in their hands every tick after
`player.setAutoCharge(true)`. It stores no energy: it draws on the batteries among the modules, and throws
`ERR_NO_ENERGY` without one (see `man player`).

### Action keys

The game's controls have four keys "Pocket Action 1" to "4" (category CC: Polyglot, unbound until the player binds
them). `registerAction(action, label, { fallback? })` takes one for the calling process: when the player holding the
pocket computer presses the key, the computer gets the event `pocket_action` with the action and the label
(`system.on('pocket_action', (action, label) => …)`). The process holds it until `unregisterAction(action)`, until it
ends or until the computer reboots; registering again changes the label. A held action throws `EBUSY`, unless the
holder registered it as a fallback: a normal registration then takes the key, and the fallback has it again once that
one is gone. `unregisterAction` returns `false` if nobody held the action and throws `EPERM` if another process does.
`getActions()` lists the registrations (`action`, `label`, `fallback`, `pid`, `active`).

The service `pocket-inventory` holds action 1 as a fallback ("Open inventory") while a shulker box is a module, and
opens it on the player's screen: `openInventory()` of the box's `pocket_module` device. The pocket computer cannot be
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

`player`, `equip`, `unequip`, `turtle`, `peripheral`.
