interface TurtlePeripheral extends IPeripheral {
    type: 'turtle';
    /** Get the turtle's upgrade slots and the upgrades in them. */
    getUpgrades(): TurtleSlots;
    /** Get the turtle's module slots and the modules in them. */
    getModules(): TurtleSlots;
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
