interface EquipmentInventoryExtras {
    /** Move items from the equipped item into the turtle's inventory. */
    pushItemsToTurtle(fromSlot: number, limit?: number, toSlot?: number): number;
    /** Move items from the turtle's inventory into the equipped item. */
    pullItemsFromTurtle(fromSlot?: number, limit?: number, toSlot?: number): number;
}
