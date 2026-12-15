/** The `internal/pocket/promises` module: `internal/pocket` with every function returning a promise instead of blocking. */
interface PocketAPIPromises {
    /** Plug a module in: search the player's inventory for an item that is one (a modem, a speaker, a compass, or any item that holds items, fluids or energy: a shulker box, a tank, a battery), starting from the selected slot, then the offhand. */
    equipModule(slot?: number): Promise<string>;
    /** Take a module out, by its device name, into the player's inventory (dropped if it is full). */
    unequipModule(name: string): Promise<boolean>;
    /** Take the module in a module slot out into the player's inventory (dropped if it is full). */
    unequipModule(slot: number): Promise<boolean>;
    /** The pocket computer's modules, by slot; empty slots are left out. */
    getModules(): Promise<PocketModuleInfo[]>;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): Promise<PocketFacing>;
    /** Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process. */
    registerAction(action: number, label: string, options?: PocketActionOptions): Promise<void>;
    /** Give up an action key the calling process holds, as a normal registration or a fallback. */
    unregisterAction(action: number): Promise<boolean>;
    /** The registered action keys, by action: for each, the normal registration and the fallback, if there are any. */
    getActions(): Promise<PocketActionRegistration[]>;
    /** The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots (energy tools do not count). */
    getEnergy(): Promise<number>;
    /** The most energy the pocket computer can carry: the summed capacity of its batteries. */
    getEnergyCapacity(): Promise<number>;
}
declare function require(id: "internal/pocket/promises"): PocketAPIPromises;
declare module "internal/pocket/promises" { const pocketPromises: PocketAPIPromises; export = pocketPromises; }
