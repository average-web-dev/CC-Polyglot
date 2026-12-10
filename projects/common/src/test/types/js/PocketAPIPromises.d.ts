/** The `internal/pocket/promises` module: `internal/pocket` with every function returning a promise instead of blocking. */
interface PocketAPIPromises {
    /** Search the player's inventory for another upgrade, replacing the existing one with that item if found. */
    equipBack(): Promise<boolean>;
    /** Remove the pocket computer's current upgrade. */
    unequipBack(): Promise<boolean>;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): Promise<PocketFacing>;
}
declare function require(id: "internal/pocket/promises"): PocketAPIPromises;
declare module "internal/pocket/promises" { const pocketPromises: PocketAPIPromises; export = pocketPromises; }
