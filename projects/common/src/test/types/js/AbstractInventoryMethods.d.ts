interface AbstractInventoryMethods {
    /** Get the size of this inventory. */
    size(): number;
    /** List all items in this inventory. */
    list(): Map<number, ItemBasicDetail>;
    /** Get detailed information about an item. */
    getItemDetail(slot: number): ItemDetail | null;
    /** Get the maximum number of items which can be stored in this slot. */
    getItemLimit(slot: number): number;
    /** Move items from one slot of this inventory to another slot of it. */
    moveItems(fromSlot: number, limit?: number, toSlot?: number): number;
    /** Push items from one inventory to another connected one. */
    pushItems(toName: string, fromSlot: number, limit?: number, toSlot?: number): number;
    /** Pull items from a connected inventory into this one. */
    pullItems(fromName: string, fromSlot: number, limit?: number, toSlot?: number): number;
}
