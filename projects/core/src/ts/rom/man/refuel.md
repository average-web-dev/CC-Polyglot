## One slot

`refuel` burns one fuel item from the selected slot, `refuel <count>` up to `<count>` of them; `--slot <n>` takes slot
`<n>` instead of the selected one. If the slot holds an energy item (a battery: anything that holds Forge Energy or
Tech Reborn Energy and is no fuel), it is equipped for a moment, charges the turtle until it is full (or with
`<count>` energy at most) and goes back into its slot.

## Everything

`refuel all` fills the turtle up, `refuel --until <level>` up to a level, from everything it carries and wears, in
this order, and stops as soon as the level is reached:

1. Fuel items in the inventory, slot by slot. With `--until` one item at a time, so that only what the level needs
   burns.
2. Energy items in the inventory, each equipped for a moment as above; a stack of them is used one item at a time.
3. Equipped batteries and other equipped items that hold energy.
4. Equipped tanks with a fuel fluid such as lava.

Energy tools (another mod's drill), equipped or carried, are left alone: an equipped one charges itself from the
turtle as it works. `--battery` takes from an equipped one too (`turtle.isTool` tells them apart).

## Equipping for a moment

An energy item goes on a free side of the turtle. Without one, it takes the place of what the other side wears (not
the pickaxe, if the other side has none), which goes back on afterwards; a modem is off the network meanwhile.
`refuel` fails with a message when the item cannot be equipped, or when a stack of energy items leaves no free slot
to take one off again.

## Only one source

`--battery` charges from the equipped batteries (energy tools included) only, `--tank` burns fluid from the equipped
tanks only; `<count>` is then the energy or the millibuckets to take at most.
