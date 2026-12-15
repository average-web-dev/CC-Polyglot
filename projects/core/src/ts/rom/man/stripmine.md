## Setting up

The turtle needs hands (craft a mechanical hand onto it) with a pickaxe in one of them: `equip right 0` puts the
pickaxe in slot 0 into the right hand. The stack that seals water and lava goes into the other hand for a moment.

Place the turtle where the first tunnel should start, facing the way the tunnels should go, with a chest directly
behind it. Give it fuel (or let it find coal on the way) and, if you like, an empty bucket: with a bucket it takes lava
sources beside its tunnels as fuel. Then run `stripmine`.

## What it does

The turtle digs a 1×1 tunnel ahead (`--length`, 32 by default). At every block it looks above, below, left and right.
A block that matches an ore filter (`--ore`, default the tag `c:ores`) is mined; with vein following (the default) the
turtle walks into it, looks around there and mines the whole vein before it carries on. Blocks on its own path are
always dug.

Junk (`--junk`, by default stone, cobblestone, deepslate, tuff, gravel, dirt, netherrack, calcite, dripstone and
flint) is thrown away as soon as it is picked up. One stack of a block that does not fall (cobblestone, stone, dirt,
netherrack) is kept: water and lava beside a tunnel are sealed with it. A lava source is taken with an empty bucket
instead and lit in the burner at once, if the turtle has room for the fuel and no flame burns.

At the end of a tunnel the turtle walks back to its entrance and goes on with the next one. It only walks to the chest
when it is nearly full, so that the next tunnel might not fit, or when it runs out of room in a tunnel. Coal and other
fuel it finds is burnt in the burner when the fuel runs low.

Filters are block or item ids (`minecraft:diamond_ore`) or tags (`c:ores`, `c:ores/diamond`; a leading `#` is
allowed). Giving `--ore` or `--junk` replaces the default list; repeat the option for several.

## Shulker boxes and backpacks

An item that holds items (a shulker box, another mod's backpack; `holds.items` in its item details), plugged in as a
module or carried in the inventory, is the turtle's storage, called a box here: what it mines goes straight into the box
after every dig, and it no longer walks to the chest when its inventory fills up. A carried box is plugged into a free
module slot once needed. When the box is full, the turtle swaps it for the next box it carries in the same module slot
(partly filled boxes first, then empty ones), and it only walks to the chest once no box has room. There it empties its
inventory and then every box into the chest; the boxes stay with the turtle. The chest is still needed.

Buckets, the sealing stack and the boxes stay in the inventory. Fuel it finds is burnt in the burner as far as the way
home and another tunnel need; the rest goes into the box, and the turtle takes it out again when its fuel runs low.

Without a box module and without a free module slot the turtle fills its inventory as usual.

## The pattern

Tunnel column c lies `c × spacing` blocks to the side and `(c × rise) mod height` blocks higher. With the defaults
(spacing 2, rise 2, height 4) the tunnels alternate between two levels two blocks apart:

    · · · · · · ·
    · · # · · · #       # a tunnel (seen from the front)
    · · · · · · ·
    # · · · # · ·

The turtle sees the cross around every tunnel block, and the crosses do not overlap: 62.5 % of the rock is looked at,
and every block it does not see has seen blocks above, below and on both sides. So every ore deposit of two or more
blocks is found (and then followed), unless it is a straight line exactly along a tunnel. To look at every block, use
`--spacing 1 --rise 2 --height 5` (100 %, each block of rock is seen once).

After `--width` tunnels (8) the pattern goes on in a band `height` blocks higher (`--down`: lower), worked back
towards the start. The way to the chest thus stays short, also with `--no-end`. Without `--tunnels` or `--no-end` the
job is one band.

## Restarts

The job saves its state in `/var/lib/stripmine` after every move, so it knows exactly where it is after the server
restarted or its chunk was unloaded. While it works, a service unit `stripmine` is enabled: when the computer boots,
it runs `stripmine --resume` on the first console, where you see its progress (the shell comes back there when the job
ends). The unit is disabled when the job ends or stops; `--no-autostart` does without it.

- Ctrl+C stops the job. `stripmine --resume` continues it later, `stripmine --reset` forgets it.
- When the fuel runs out or the chest is full, the turtle comes back to the start and stops. Refuel it or empty the
  chest, then run `stripmine --resume`.
- The turtle keeps track of which way it faces itself. If it restarted in the middle of a turn, it turns once around
  and compares the blocks beside it with what it knows (the way it came, its tunnel, the chest). Should that not be
  clear (in a cave), it stops: turn it to face along the tunnels and run `stripmine --resume --facing-ahead`.
- Without fuel use on the server (`turtlesNeedFuel` off) the turtle cannot tell from its fuel whether a move under way
  at a restart happened; it asks GPS if there is a GPS network, and otherwise assumes it did not.
