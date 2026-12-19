interface TurtleAPI {
    /** Move the turtle forward one block. */
    forward(): boolean;
    /** Move the turtle backwards one block. */
    back(): boolean;
    /** Move the turtle up one block. */
    up(): boolean;
    /** Move the turtle down one block. */
    down(): boolean;
    /** Rotate the turtle 90 degrees to the left. */
    turnLeft(): boolean;
    /** Rotate the turtle 90 degrees to the right. */
    turnRight(): boolean;
    /** The direction the turtle faces in the world: north, south, east or west, as a vector ({ x: 0, y: 0, z: -1 } is north). */
    getFacing(): DirectionVector;
    /** Break the block in front of the turtle with the item in a hand, as a player's left click does. */
    dig(hand?: TurtleSide, options?: DigOptions): boolean;
    /** Attempt to break the block above the turtle. */
    digUp(hand?: TurtleSide, options?: DigOptions): boolean;
    /** Attempt to break the block below the turtle. */
    digDown(hand?: TurtleSide, options?: DigOptions): boolean;
    /** Right-click in front of the turtle with the item in a hand, as a player does. */
    use(hand?: TurtleSide, options?: UseOptions): boolean;
    /** Right-click the block above the turtle. */
    useUp(hand?: TurtleSide, options?: UseOptions): boolean;
    /** Right-click the block below the turtle. */
    useDown(hand?: TurtleSide, options?: UseOptions): boolean;
    /** Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if there is no inventory. */
    drop(count?: number): number;
    /** Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is no inventory. */
    dropUp(count?: number): number;
    /** Drop the currently selected stack into the inventory below the turtle, or as an item into the world if there is no inventory. */
    dropDown(count?: number): number;
    /** Change the currently selected slot. */
    select(slot: number): void;
    /** The number of slots in the turtle's inventory: 9 on a normal turtle, 16 on an advanced one. */
    getInventorySize(): number;
    /** Get the number of items in the given slot. */
    getItemCount(slot?: number): number;
    /** Get the remaining number of items which may be stored in this stack. */
    getItemSpace(slot?: number): number;
    /** Check if there is a solid block in front of the turtle. */
    detect(): boolean;
    /** Check if there is a solid block above the turtle. */
    detectUp(): boolean;
    /** Check if there is a solid block below the turtle. */
    detectDown(): boolean;
    /** Check if the block in front of the turtle is equal to the item in the currently selected slot. */
    compare(): boolean;
    /** Check if the block above the turtle is equal to the item in the currently selected slot. */
    compareUp(): boolean;
    /** Check if the block below the turtle is equal to the item in the currently selected slot. */
    compareDown(): boolean;
    /** Attack the entity in front of the turtle with the item in a hand, as a player's left click does: with the item's attack damage and enchantments (Sharpness, Fire Aspect, Looting), and the item wears as the server's tool_durability says. */
    attack(hand?: TurtleSide): boolean;
    /** Attack the entity above the turtle. */
    attackUp(hand?: TurtleSide): boolean;
    /** Attack the entity below the turtle. */
    attackDown(hand?: TurtleSide): boolean;
    /** Suck an item from the inventory in front of the turtle, or from an item floating in the world. */
    suck(count?: number): number;
    /** Suck an item from the inventory above the turtle, or from an item floating in the world. */
    suckUp(count?: number): number;
    /** Suck an item from the inventory below the turtle, or from an item floating in the world. */
    suckDown(count?: number): number;
    /** Get the amount of energy (Forge Energy) this turtle currently holds. */
    getEnergy(): number;
    /** Determine whether this turtle consumes energy to move. */
    isEnergyNeeded(): boolean;
    /** Light one item in the turtle's burner. */
    burn(): number;
    /** Move items from the selected slot into the turtle's burner. */
    fillBurner(count?: number): number;
    /** Move items from the turtle's burner into the selected slot: an empty bucket that a lava bucket left, a charged battery, fuel that is not needed. */
    emptyBurner(count?: number): number;
    /** Get what the turtle's burner holds and does: the item in its slot, the flame, the mode for energy items. */
    getBurner(): BurnerState;
    /** Set what the burner does with an item that holds energy (a battery) in its slot: "charge" charges it from the turtle (at most the turtle's discharge rate per tick), "discharge" empties it into the turtle (at most the turtle's charge rate), "off" (the default) leaves it alone. */
    setBurnerMode(mode: "charge" | "discharge" | "off"): void;
    /** Compare the item in the currently selected slot to the item in another slot. */
    compareTo(slot: number): boolean;
    /** Move an item from the selected slot to another one. */
    transferTo(slot: number, count?: number): number;
    /** Get the currently selected slot. */
    getSelectedSlot(): number;
    /** Get the maximum amount of energy (Forge Energy) this turtle can hold. */
    getEnergyCapacity(): number;
    /** Get the amount of fuel (Forge Energy) a single movement consumes. */
    getEnergyPerMovement(): number;
    /** Set how much Forge Energy (FE/t) this turtle accepts from the given side when charged by an adjacent block. */
    setChargeRate(side: ComputerSide, rate: number): void;
    /** Get how much Forge Energy (FE/t) this turtle accepts from the given side. */
    getChargeRate(side: ComputerSide): number;
    /** Set how much Forge Energy (FE/t) this turtle emits to the given side when discharged by an adjacent block. */
    setDischargeRate(side: ComputerSide, rate: number): void;
    /** Get how much Forge Energy (FE/t) this turtle emits to the given side. */
    getDischargeRate(side: ComputerSide): number;
    /** Get this turtle's maximum charge rate (FE/t), from the server config for its kind (normal or advanced) and its upgrades. */
    getMaxChargeRate(): number;
    /** Get this turtle's maximum discharge rate (FE/t), from the server config for its kind (normal or advanced) and its upgrades. */
    getMaxDischargeRate(): number;
    /** Push energy out of this turtle into the energy store of the block on the given side. */
    transferEnergy(side: ComputerSide, amount: number): number;
    /** Pull energy from the energy store of the block on the given side into this turtle. */
    absorbEnergy(side: ComputerSide, amount: number): number;
    /** Plug the item in the selected slot in as a module: a modem, a speaker, a compass, a crafting table, or any item that holds items, fluids or energy (a shulker box, a tank, a battery; a tool that holds something is only its store there). */
    equipModule(slot?: number): string;
    /** Take a module out, by its device name, into the selected slot (or the next one with room; dropped if the inventory is full). */
    unequipModule(name: string): boolean;
    /** Take the module in a module slot out into the selected slot (or the next one with room; dropped if the inventory is full). */
    unequipModule(slot: number): boolean;
    /** The turtle's modules, by slot; empty slots are left out. */
    getModules(): ModuleInfo[];
    /** Put an item from the inventory into a hand: the selected (or given) slot and the hand swap their items, whole stacks, as a player swaps with their hand. */
    equip(hand: TurtleSide, slot?: number): ItemDetail | null;
    /** Take the item out of a hand into the selected slot (or the next one with room; dropped if the inventory is full). */
    unequip(hand: TurtleSide): boolean;
    /** The details of the item in a hand, with its wear for a tool. */
    getHand(hand: TurtleSide): ItemDetail | null;
    /** Whether the turtle has hands: whether one of its upgrades is the mechanical hand. */
    hasHands(): boolean;
    /** Whether the turtle has a crafting grid: whether one of its upgrades is the crafting upgrade (a crafting table). */
    hasCrafting(): boolean;
    /** What the crafting grid holds. */
    getGrid(): Map<number, ItemBasicDetail> | null;
    /** Move items from the selected slot into a slot of the crafting grid, where they stack with the same item. */
    toGrid(gridSlot: number, count?: number): number;
    /** Move items from a slot of the crafting grid into the selected slot, or the next ones with room. */
    fromGrid(gridSlot: number, count?: number): number;
    /** Move everything in the crafting grid into the inventory, from the selected slot on. */
    clearGrid(): number;
    /** Craft with the items in the crafting grid, as a crafting table does with the same pattern. */
    craft(count?: number): boolean;
    /** Whether the item in a hand digs what a pickaxe digs: a pickaxe (minecraft:pickaxes), a mining tool (c:tools/mining_tool), or another tool that harvests stone (another mod's drill). */
    isMiningTool(hand: TurtleSide): boolean;
    /** Whether the item in an inventory slot is a mining tool, as isMiningTool(hand) would say once it is in a hand. */
    isMiningTool(slot: number): boolean;
    /** Whether the item in a hand is a tool (a pickaxe, a sword, shears, another mod's drill). */
    isTool(hand: TurtleSide): boolean;
    /** Whether the item in an inventory slot is a tool, as isTool(hand) would say once it is in a hand. */
    isTool(slot: number): boolean;
    /** Get information about the block in front of the turtle. */
    inspect(): BlockDetail | null;
    /** Get information about the block above the turtle. */
    inspectUp(): BlockDetail | null;
    /** Get information about the block below the turtle. */
    inspectDown(): BlockDetail | null;
    /** Get information about the entity in front of the turtle: the one attack would hit. */
    inspectEntity(): EntityDetail | null;
    /** Get information about the entity above the turtle. */
    inspectEntityUp(): EntityDetail | null;
    /** Get information about the entity below the turtle. */
    inspectEntityDown(): EntityDetail | null;
    /** Get information about the items in the given slot. */
    getItemDetail(slot?: number, detailed?: boolean): ItemDetail | null;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/turtle"): TurtleAPI;
declare module "internal/turtle" { const turtle: TurtleAPI; export = turtle; }
