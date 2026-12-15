interface PocketAPI {
    /** Plug a module in: search the player's inventory for an item that is one (a modem, a speaker, a compass, or any item that holds items, fluids or energy: a shulker box, a tank, a battery), starting from the selected slot, then the offhand. */
    equipModule(slot?: number): string;
    /** Take a module out, by its device name, into the player's inventory (dropped if it is full). */
    unequipModule(name: string): boolean;
    /** Take the module in a module slot out into the player's inventory (dropped if it is full). */
    unequipModule(slot: number): boolean;
    /** The pocket computer's modules, by slot; empty slots are left out. */
    getModules(): PocketModuleInfo[];
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): PocketFacing;
    /** Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process. */
    registerAction(action: number, label: string, options?: PocketActionOptions): void;
    /** Give up an action key the calling process holds, as a normal registration or a fallback. */
    unregisterAction(action: number): boolean;
    /** The registered action keys, by action: for each, the normal registration and the fallback, if there are any. */
    getActions(): PocketActionRegistration[];
    /** The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots (energy tools do not count). */
    getEnergy(): number;
    /** The most energy the pocket computer can carry: the summed capacity of its batteries. */
    getEnergyCapacity(): number;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/pocket"): PocketAPI;
declare module "internal/pocket" { const pocket: PocketAPI; export = pocket; }
