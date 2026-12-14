/** The `internal/pocket/promises` module: `internal/pocket` with every function returning a promise instead of blocking. */
interface PocketAPIPromises {
    /** Search the player's inventory for another upgrade, replacing the one in a slot with that item if found. */
    equip(side?: "top" | "bottom"): Promise<boolean>;
    /** Remove the upgrade in one of the pocket computer's slots. */
    unequip(side?: "top" | "bottom"): Promise<boolean>;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): Promise<PocketFacing>;
    /** What the player carrying the pocket computer looks at: the block or entity under their crosshair, within their reach, as they see it. */
    inspect(): Promise<PocketTargetDetail | null>;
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
