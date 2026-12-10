interface CraftingTablePeripheral extends IPeripheral {
    type: 'workbench';
    /** Craft items using the recipe in the turtle's inventory. */
    craft(count?: number): boolean;
}
