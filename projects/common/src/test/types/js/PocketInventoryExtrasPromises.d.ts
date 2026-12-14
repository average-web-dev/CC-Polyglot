/** `PocketInventoryExtras` as returned through a `/promises` module: every method returns a promise. */
interface PocketInventoryExtrasPromises {
    /** Open the equipped box's inventory on the screen of the player carrying the pocket computer, as a placed box's. */
    openInventory(): Promise<void>;
}
