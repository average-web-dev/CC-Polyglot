interface PocketAPI {
    /** Search the player's inventory for another upgrade, replacing the one in a slot with that item if found. */
    equip(side?: "top" | "bottom"): boolean;
    /** Remove the upgrade in one of the pocket computer's slots. */
    unequip(side?: "top" | "bottom"): boolean;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): PocketFacing;
    /** What the player carrying the pocket computer looks at: the block or entity under their crosshair, within their reach, as they see it. */
    inspect(): PocketTargetDetail | null;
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
