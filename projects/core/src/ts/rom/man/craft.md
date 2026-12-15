## The pattern

`craft` needs the crafting upgrade (a crafting table in one of the turtle's upgrade slots), which gives the turtle a
crafting grid of its own. What lies in the grid is the pattern: `craft` refills every filled grid slot from the
inventory with the same item and crafts, again and again, until the items run out or `<count>` crafts are done. It
always leaves one item in every grid slot, so the pattern stays for the next time; `--all` (`-a`) uses those up as
well.

The results go into the inventory, from the selected slot on; what does not fit is dropped. What a recipe leaves (the
empty bucket of a cake) stays in its grid slot.

## Setting a pattern

`craft --load` (`-l`) lays the inventory's top-left 3 × 3 slots into the empty grid, as the recipe would lie on a
crafting table, and then crafts. A script puts items into the grid with `turtle.toGrid(gridSlot, count?)` (see
`man turtle`). `craft --clear` (`-c`) moves everything in the grid back into the inventory and crafts nothing.
