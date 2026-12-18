interface PlayerAPI {
    /** The number of slots of the player's inventory: 41 (36 for the hotbar and the rest, 4 for the armour, 1 for the offhand). */
    size(): number;
    /** List the player's items: a map with an entry for each slot that holds something, with some basic information (the item's name, the count and the hash of its components). */
    list(): Map<number, ItemBasicDetail>;
    /** Detailed information about the item in one of the player's slots: durability, energy, what it holds, its components. */
    getItemDetail(slot: number): ItemDetail | null;
    /** Which slots the player's hands are, and where the pocket computer is. */
    getHands(): PlayerHands;
    /** What the player looks at: the block or entity under their crosshair, within their reach, as they see it. */
    inspect(): PlayerTarget | null;
    /** The player's state: health, hunger, air, fire, effects. */
    getState(): PlayerState;
    /** Charge an item of the player from the pocket computer's batteries. */
    chargeItem(slot: number, limit?: number): number;
    /** Take energy from an item of the player into the pocket computer's batteries. */
    dischargeItem(slot: number, limit?: number): number;
    /** Charge the items in the player's hands every tick, as much as they and the pocket computer's batteries allow. */
    setAutoCharge(enabled: boolean): void;
    /** Whether the items in the player's hands are charged every tick. */
    isAutoCharge(): boolean;
    /** List the items inside an item that holds items in one of the player's slots (a shulker box, another mod's backpack), as list does for the player. */
    listContainer(slot: number): Map<number, ItemBasicDetail> | null;
    /** Detailed information about an item inside an item container in one of the player's slots. */
    getContainerItemDetail(slot: number, inner: number): ItemDetail | null;
    /** Move items from one of the player's slots to another: into an empty slot or onto the same item. */
    moveItem(from: number, to: number, limit?: number): number;
    /** Swap the items of two of the player's slots, as a player swaps armour or a tool. */
    swapItems(first: number, second: number): boolean;
    /** Drop items from one of the player's slots, as the player throws them. */
    dropItem(slot: number, count?: number): number;
    /** Move items from one of the player's slots into an item container in another slot (a shulker box, a backpack). */
    pushToContainer(slot: number, from: number, limit?: number, inner?: number): number;
    /** Move items out of an item container in one of the player's slots into the player's inventory. */
    pullFromContainer(slot: number, inner: number, limit?: number, to?: number): number;
    /** What the pocket computer's crafting grid holds. */
    getGrid(): Map<number, ItemBasicDetail> | null;
    /** Move items from one of the player's slots into a slot of the crafting grid, where they stack with the same item. */
    toGrid(slot: number, gridSlot: number, count?: number): number;
    /** Move items from a slot of the crafting grid into the player's inventory. */
    fromGrid(gridSlot: number, count?: number, slot?: number): number;
    /** Move everything in the crafting grid into the player's inventory; what does not fit stays in the grid. */
    clearGrid(): number;
    /** Craft with the items in the crafting grid, as a crafting table does with the same pattern. */
    craft(count?: number): boolean;
    /** Use an item as the player themself on what they look at (inspect): shear a sheep, milk a cow, place a block, press a button. */
    use(slot?: number, options?: PlayerUseOptions): boolean;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/player"): PlayerAPI;
declare module "internal/player" { const player: PlayerAPI; export = player; }
