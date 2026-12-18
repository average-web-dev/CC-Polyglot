# player

The player carrying the pocket computer (only on pocket computers): `import player from 'player'`. Only ever the player
carrying this pocket computer; on a lectern or on the ground every function throws `ERR_POCKET_NO_PLAYER`.

Slots are the player's inventory: 0–8 the hotbar, 9–35 the rest, 36–39 the armour (feet, legs, chest, head) and 40 the
offhand. The names follow an `inventory` device: `size()`, `list()`, `getItemDetail(slot)`; `getHands()` gives the main
hand's slot, the offhand's and the pocket computer's.

### What the player looks at

`inspect()` describes the block or entity under the player's crosshair, within their reach, as they see it (other
players are looked through): `{ kind: 'block', face, distance, vector, block }`, `{ kind: 'entity', distance, vector,
entity }`, or `null`. There are no coordinates; `distance` is in blocks from the player's eyes, `vector` the way there.
`use()` and a tank module's `pump` / `pour` act on the same target.

### The player upgrade and the server

Reading the items, the hands and the target works unless the server's `pocket.player_access` is `off` (`EPERM`). The
rest needs the player upgrade (an armour stand for now) in the pocket computer's upgrade slots
(`ERR_NO_PLAYER_UPGRADE`):

- `getState()`: health, food, air, fire, effects, experience level;
- `listContainer(slot)`, `getContainerItemDetail(slot, inner)`: the contents of a shulker box or backpack in a slot.

Changing things also needs `pocket.player_access` at `full` (`EPERM` under `read_only`):

- `moveItem(from, to, limit?)`, `swapItems(a, b)`, `dropItem(slot, count?)`;
- `pushToContainer(slot, from, limit?, inner?)`, `pullFromContainer(slot, inner, limit?, to?)`;
- `use(slot?, { sneak? })`: use an item as the player on what they look at (shear a sheep, milk a cow, place a
  block). The pocket computer must be in a hand (`ERR_POCKET_NOT_HELD`); the item of `slot` goes into the other hand
  for the use and comes back. Items used over time (food, potions, bow, shield) throw `ERR_PLAYER_CANNOT_USE`.

### Charging

With the charger upgrade (`ERR_NO_CHARGER` without), `chargeItem(slot, limit?)` charges an item of the player from the
batteries among the pocket computer's modules (`ERR_NO_ENERGY` without one), `dischargeItem(slot, limit?)` takes energy
back; both return the energy moved. `setAutoCharge(true)` charges whatever is in the player's hands every tick, until
switched off, the charger is removed or the computer restarts; `isAutoCharge()` tells.

Armour slots take one piece of their kind; armour with Curse of Binding stays (`ERR_PLAYER_SLOT`). The pocket computer
itself is never moved, dropped or used (`EBUSY`).

```ts
import player from 'player';

// Burning: put on the fire protection chestplate from slot 20.
if (player.getState().onFire) player.swapItems(20, 38);
```

### Crafting

With the crafting upgrade (a crafting table) the pocket computer has a 3 × 3 crafting grid, slots 0 to 8 row by row,
which the player also fills on its crafting page. `getGrid()` lists it (`null` without the upgrade; player upgrade),
`toGrid(slot, gridSlot, count?)` and `fromGrid(gridSlot, count?, slot?)` move items between the player's slots and the
grid, `clearGrid()` empties it into the inventory, `craft(count?)` crafts into the inventory (`ERR_POCKET_NO_RECIPE`).
These need the player upgrade and full access; `ERR_POCKET_NO_CRAFTING` without the crafting upgrade.

```ts
import player from 'player';

player.toGrid(9, 0);   // a log from slot 9
player.craft();        // planks into the inventory
```

### Events

With the player upgrade (and `pocket.player_access` not `off`) the pocket computer hears its player:

- `player_use` (hand, slot, item, sneaking, target): a right click; the target is `null` for the air;
- `player_attack` (slot, item, sneaking, target): a left click; `null` for the air;
- `player_inventory` (slots): items changed, at most once per tick;
- `player_damage` (amount, source, attacker, health), `player_burning` (burning);
- `player_effect` (name, change, amplifier, duration): `added`, `removed` or `changed`.

A click gives one event; what the program does with `use()` gives none.

```ts
import system from 'system';

system.on('player_inventory', (slots) => console.log(`changed: ${slots.join(', ')}`));
```

## See also

`pocket`, `peripheral`.
