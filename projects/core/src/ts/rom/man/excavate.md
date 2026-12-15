## Setting up

The turtle needs hands (craft a mechanical hand onto it) with a pickaxe in one of them: `equip right 0` puts the
pickaxe in slot 0 into the right hand.

Place the turtle at a corner of the pit, facing along one of its sides, with a chest directly behind it. The pit lies
ahead of and to the right of the turtle, starting at the layer below it. Give it fuel; fuel items it digs up go
into its burner and are burnt when it runs low.

## What it does

The turtle digs the pit layer by layer, down to bedrock or `--depth` layers. When its inventory is full, it walks to
the chest, empties its inventory there and comes back to where it stopped. At the end it walks home and unloads once
more. It also goes home early when its fuel only just suffices for the way back, or when something blocks it.

## Shulker boxes and backpacks

An item that holds items (a shulker box, another mod's backpack; `holds.items` in its item details), plugged in as a
module or carried in the inventory, is the turtle's storage, called a box here: what it digs goes straight into the box
after every block, and it no longer walks to the chest when its inventory fills up. A carried box is plugged into a free
module slot once needed. When the box is full, the turtle swaps it for the next box it carries in the same module slot
(partly filled boxes first, then empty ones), and it only walks to the chest once no box has room. There it empties its
inventory and then every box into the chest; the boxes stay with the turtle. The chest is still needed.

Fuel it digs up goes into the burner as far as it fits and is burnt as far as the way home and another layer need;
the rest goes into the box, and the turtle takes it out again when its fuel runs low.

Without a box module and without a free module slot the turtle fills its inventory as usual.
