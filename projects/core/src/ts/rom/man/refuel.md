## The burner

A turtle burns fuel in its burner, a slot of its own outside the inventory. Nothing burns by itself: `refuel` moves one
item from the slot into the burner, lights it and waits until its energy has come in (a coal: 8,000 FE over 160 ticks
at a turtle's 50 FE per tick), then the next one. What an item leaves (the empty bucket of a lava bucket) goes back
into its slot. With `--no-wait` (`-n`) it lights one item and returns at once; the flame burns on, and
`refuel --status` shows it. The burner must be free: an item of another kind in it is put into a free slot first, and
a flame that still burns is waited for (with `--no-wait`, refuel fails).

## One slot

`refuel` burns one fuel item from the selected slot, `refuel <count>` up to `<count>` of them, one after another;
`--slot <n>` takes slot `<n>` instead of the selected one. If the slot holds an energy item (a battery: anything that
holds Forge Energy or Tech Reborn Energy and is no fuel), one of them goes into the burner, discharges into the turtle
until the turtle is full (or `<count>` energy has come in; the last tick may bring a little more) and goes back into its
slot.

## Everything

`refuel all` fills the turtle up, `refuel --until <level>` up to a level, from everything it carries and wears, in
this order, and stops as soon as the level is reached:

1. Fuel items in the inventory, slot by slot, one item at a time, so that only what the level needs burns.
2. Energy items in the inventory, each discharged in the burner as above; a stack of them one item at a time.
3. Equipped batteries and other equipped items that hold energy.
4. Equipped tanks with a fuel fluid such as lava, burnt in the burner as well.

Energy tools (another mod's drill), equipped or carried, are left alone: an equipped one charges itself from the
turtle as it works. `--battery` takes from an equipped one too (`turtle.isTool` tells them apart).

## Only one source

`--battery` charges from the equipped batteries (energy tools included) only, `--tank` burns fluid from the equipped
tanks only; `<count>` is then the energy or the millibuckets to take at most. A tank first burns one millibucket to
learn what it gives, then what the level needs as one flame.

## Burning by itself

The `auto-burn` service lights the burner's own fuel whenever the burner is idle, if the OS setting `turtle.autoBurn`
is on (`config set turtle.autoBurn true`); `turtle.autoBurnBelow` (an energy level in FE, by default the capacity) lights
only below that level (`config set turtle.autoBurnBelow 100000`). It only burns what is already in the burner.
