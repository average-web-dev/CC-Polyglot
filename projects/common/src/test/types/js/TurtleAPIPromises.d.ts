/** The `internal/turtle/promises` module: `internal/turtle` with every function returning a promise instead of blocking. */
interface TurtleAPIPromises {
    /** Move the turtle forward one block. */
    forward(): Promise<Result>;
    /** Move the turtle backwards one block. */
    back(): Promise<Result>;
    /** Move the turtle up one block. */
    up(): Promise<Result>;
    /** Move the turtle down one block. */
    down(): Promise<Result>;
    /** Rotate the turtle 90 degrees to the left. */
    turnLeft(): Promise<Result>;
    /** Rotate the turtle 90 degrees to the right. */
    turnRight(): Promise<Result>;
    /** The direction the turtle faces in the world: north, south, east or west, as a vector ({ x: 0, y: 0, z: -1 } is north). */
    getFacing(): Promise<DirectionVector>;
    /** Attempt to break the block in front of the turtle. */
    dig(side?: TurtleSide, options?: DigOptions): Promise<Result>;
    /** Attempt to break the block above the turtle. */
    digUp(side?: TurtleSide, options?: DigOptions): Promise<Result>;
    /** Attempt to break the block below the turtle. */
    digDown(side?: TurtleSide, options?: DigOptions): Promise<Result>;
    /** Right-click the block in front of the turtle, as a player does. */
    use(side?: TurtleSide, options?: UseOptions): Promise<Result>;
    /** Right-click the block above the turtle. */
    useUp(side?: TurtleSide, options?: UseOptions): Promise<Result>;
    /** Right-click the block below the turtle. */
    useDown(side?: TurtleSide, options?: UseOptions): Promise<Result>;
    /** Place a block or item into the world in front of the turtle. */
    place(options?: PlaceOptions): Promise<Result>;
    /** Place a block or item into the world above the turtle. */
    placeUp(options?: PlaceOptions): Promise<Result>;
    /** Place a block or item into the world below the turtle. */
    placeDown(options?: PlaceOptions): Promise<Result>;
    /** Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if there is no inventory. */
    drop(count?: number): Promise<Result>;
    /** Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is no inventory. */
    dropUp(count?: number): Promise<Result>;
    /** Drop the currently selected stack into the inventory below the turtle, or as an item into the world if there is no inventory. */
    dropDown(count?: number): Promise<Result>;
    /** Change the currently selected slot. */
    select(slot: number): Promise<void>;
    /** Get the number of items in the given slot. */
    getItemCount(slot?: number): Promise<number>;
    /** Get the remaining number of items which may be stored in this stack. */
    getItemSpace(slot?: number): Promise<number>;
    /** Check if there is a solid block in front of the turtle. */
    detect(): Promise<boolean>;
    /** Check if there is a solid block above the turtle. */
    detectUp(): Promise<boolean>;
    /** Check if there is a solid block below the turtle. */
    detectDown(): Promise<boolean>;
    /** Check if the block in front of the turtle is equal to the item in the currently selected slot. */
    compare(): Promise<boolean>;
    /** Check if the block above the turtle is equal to the item in the currently selected slot. */
    compareUp(): Promise<boolean>;
    /** Check if the block below the turtle is equal to the item in the currently selected slot. */
    compareDown(): Promise<boolean>;
    /** Attack the entity in front of the turtle. */
    attack(side?: TurtleSide): Promise<Result>;
    /** Attack the entity above the turtle. */
    attackUp(side?: TurtleSide): Promise<Result>;
    /** Attack the entity below the turtle. */
    attackDown(side?: TurtleSide): Promise<Result>;
    /** Suck an item from the inventory in front of the turtle, or from an item floating in the world. */
    suck(count?: number): Promise<Result>;
    /** Suck an item from the inventory above the turtle, or from an item floating in the world. */
    suckUp(count?: number): Promise<Result>;
    /** Suck an item from the inventory below the turtle, or from an item floating in the world. */
    suckDown(count?: number): Promise<Result>;
    /** Get the amount of energy (Forge Energy) this turtle currently holds. */
    getEnergy(): Promise<number>;
    /** Determine whether this turtle consumes energy to move. */
    isEnergyNeeded(): Promise<boolean>;
    /** Refuel this turtle. */
    refuel(count?: number): Promise<Result>;
    /** Compare the item in the currently selected slot to the item in another slot. */
    compareTo(slot: number): Promise<boolean>;
    /** Move an item from the selected slot to another one. */
    transferTo(slot: number, count?: number): Promise<Result>;
    /** Get the currently selected slot. */
    getSelectedSlot(): Promise<number>;
    /** Get the maximum amount of energy (Forge Energy) this turtle can hold. */
    getEnergyCapacity(): Promise<number>;
    /** Get the amount of fuel (Forge Energy) a single movement consumes. */
    getEnergyPerMovement(): Promise<number>;
    /** Set how much Forge Energy (FE/t) this turtle accepts from the given side when charged by an adjacent block. */
    setChargeRate(side: ComputerSide, rate: number): Promise<void>;
    /** Get how much Forge Energy (FE/t) this turtle accepts from the given side. */
    getChargeRate(side: ComputerSide): Promise<number>;
    /** Set how much Forge Energy (FE/t) this turtle emits to the given side when discharged by an adjacent block. */
    setDischargeRate(side: ComputerSide, rate: number): Promise<void>;
    /** Get how much Forge Energy (FE/t) this turtle emits to the given side. */
    getDischargeRate(side: ComputerSide): Promise<number>;
    /** Get the server-configured maximum charge rate (FE/t). */
    getMaxChargeRate(): Promise<number>;
    /** Get the server-configured maximum discharge rate (FE/t). */
    getMaxDischargeRate(): Promise<number>;
    /** Push energy out of this turtle into the energy store of the block on the given side. */
    transferEnergy(side: ComputerSide, amount: number): Promise<number>;
    /** Pull energy from the energy store of the block on the given side into this turtle. */
    absorbEnergy(side: ComputerSide, amount: number): Promise<number>;
    /** Equip (or unequip) an item on the left side of this turtle. */
    equipLeft(): Promise<Result>;
    /** Equip (or unequip) an item on the right side of this turtle. */
    equipRight(): Promise<Result>;
    /** Get the upgrade currently equipped on the left of the turtle. */
    getEquippedLeft(): Promise<ItemDetail | null>;
    /** Get the upgrade currently equipped on the right of the turtle. */
    getEquippedRight(): Promise<ItemDetail | null>;
    /** Whether the tool equipped on a side digs what a pickaxe digs: a pickaxe (minecraft:pickaxes), a mining tool (c:tools/mining_tool), or another tool that harvests stone (another mod's drill). */
    isMiningTool(side: TurtleSide): Promise<boolean>;
    /** Whether the item in an inventory slot is a mining tool, as isMiningTool(side) would say once it is equipped. */
    isMiningTool(slot: number): Promise<boolean>;
    /** Get information about the block in front of the turtle. */
    inspect(): Promise<InspectResult>;
    /** Get information about the block above the turtle. */
    inspectUp(): Promise<InspectResult>;
    /** Get information about the block below the turtle. */
    inspectDown(): Promise<InspectResult>;
    /** Get information about the items in the given slot. */
    getItemDetail(slot?: number, detailed?: false): Promise<ItemBasicDetail | null>;
    getItemDetail(slot: number | undefined, detailed: boolean): Promise<ItemDetail | null>;
}
declare function require(id: "internal/turtle/promises"): TurtleAPIPromises;
declare module "internal/turtle/promises" { const turtlePromises: TurtleAPIPromises; export = turtlePromises; }
