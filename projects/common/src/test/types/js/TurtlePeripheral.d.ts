interface TurtlePeripheral extends IPeripheral {
    type: 'turtle';
    /** Get the turtle's upgrade slots and the upgrades in them. */
    getUpgrades(): TurtleSlots;
    /** Get the turtle's module slots and the modules in them. */
    getModules(): TurtleSlots;
    /** Get what the turtle's hands hold, with the wear of a tool, as the turtle's own turtle.getHand(hand) reports it. */
    getHands(): HandItems | null;
    /** Get the turtle's crafting grid and what it holds. */
    getGrid(): TurtleSlots | null;
    /** Get what the turtle's burner holds and does, as the turtle's own turtle.getBurner() reports it. */
    getBurner(): BurnerState;
    /** Move the upgrade in a slot to another inventory. */
    pushUpgrade(slot: number, toName: string, toSlot?: number): number;
    /** Move an upgrade for turtles from another inventory into an upgrade slot. */
    pullUpgrade(fromName: string, fromSlot: number, slot?: number): number;
    /** Move the module in a slot to another inventory. */
    pushModule(slot: number, toName: string, toSlot?: number): number;
    /** Move a module from another inventory into a module slot. */
    pullModule(fromName: string, fromSlot: number, slot?: number): number;
    /** Move items out of one of the turtle's hands to another inventory. */
    pushHand(hand: TurtleSide, toName: string, limit?: number, toSlot?: number): number;
    /** Move items from another inventory into one of the turtle's hands, which holds a stack of anything but items that need aiming (a bow, a crossbow, a trident, anything thrown). */
    pullHand(fromName: string, fromSlot: number, hand: TurtleSide, limit?: number): number;
    /** Move items out of a slot of the turtle's crafting grid to another inventory. */
    pushGrid(gridSlot: number, toName: string, limit?: number, toSlot?: number): number;
    /** Move items from another inventory into a slot of the turtle's crafting grid. */
    pullGrid(fromName: string, fromSlot: number, gridSlot: number, limit?: number): number;
    /** Move items out of the burner to another inventory. */
    pushBurner(toName: string, limit?: number, toSlot?: number): number;
    /** Move fuel or an item that holds energy from another inventory into the burner. */
    pullBurner(fromName: string, fromSlot: number, limit?: number): number;
    /** Turn the other computer on. */
    turnOn(): void;
    /** Shutdown the other computer. */
    shutdown(): void;
    /** Reboot or turn on the other computer. */
    reboot(): void;
    /** Get the other computer's ID. */
    getID(): number;
    /** Determine if the other computer is on. */
    isOn(): boolean;
    /** Get the other computer's label. */
    getLabel(): string | null;
}
