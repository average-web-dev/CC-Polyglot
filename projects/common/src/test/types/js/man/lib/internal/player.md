## Functions

Generated from the declarations of the native module `internal/player`.

- `size(): number`: The number of slots of the player's inventory: 41 (36 for the hotbar and the rest, 4 for the armour, 1 for the offhand).
- `list(): Map<number, ItemBasicDetail>`: List the player's items: a map with an entry for each slot that holds something, with some basic information (the item's name, the count and the hash of its components).
- `getItemDetail(slot: number): ItemDetail | null`: Detailed information about the item in one of the player's slots: durability, energy, what it holds, its components.
- `getHands(): PlayerHands`: Which slots the player's hands are, and where the pocket computer is.
- `inspect(): PlayerTarget | null`: What the player looks at: the block or entity under their crosshair, within their reach, as they see it.
- `getState(): PlayerState`: The player's state: health, hunger, air, fire, effects.
- `chargeItem(slot: number, limit?: number): number`: Charge an item of the player from the pocket computer's batteries.
- `dischargeItem(slot: number, limit?: number): number`: Take energy from an item of the player into the pocket computer's batteries.
- `setAutoCharge(enabled: boolean): void`: Charge the items in the player's hands every tick, as much as they and the pocket computer's batteries allow.
- `isAutoCharge(): boolean`: Whether the items in the player's hands are charged every tick.
- `listContainer(slot: number): Map<number, ItemBasicDetail> | null`: List the items inside an item that holds items in one of the player's slots (a shulker box, another mod's backpack), as list does for the player.
- `getContainerItemDetail(slot: number, inner: number): ItemDetail | null`: Detailed information about an item inside an item container in one of the player's slots.
- `moveItem(from: number, to: number, limit?: number): number`: Move items from one of the player's slots to another: into an empty slot or onto the same item.
- `swapItems(first: number, second: number): boolean`: Swap the items of two of the player's slots, as a player swaps armour or a tool.
- `dropItem(slot: number, count?: number): number`: Drop items from one of the player's slots, as the player throws them.
- `pushToContainer(slot: number, from: number, limit?: number, inner?: number): number`: Move items from one of the player's slots into an item container in another slot (a shulker box, a backpack).
- `pullFromContainer(slot: number, inner: number, limit?: number, to?: number): number`: Move items out of an item container in one of the player's slots into the player's inventory.
- `getGrid(): Map<number, ItemBasicDetail> | null`: What the pocket computer's crafting grid holds.
- `toGrid(slot: number, gridSlot: number, count?: number): number`: Move items from one of the player's slots into a slot of the crafting grid, where they stack with the same item.
- `fromGrid(gridSlot: number, count?: number, slot?: number): number`: Move items from a slot of the crafting grid into the player's inventory.
- `clearGrid(): number`: Move everything in the crafting grid into the player's inventory; what does not fit stays in the grid.
- `craft(count?: number): boolean`: Craft with the items in the crafting grid, as a crafting table does with the same pattern.
- `use(slot?: number, options?: PlayerUseOptions): boolean`: Use an item as the player themself on what they look at (inspect): shear a sheep, milk a cow, place a block, press a button.
