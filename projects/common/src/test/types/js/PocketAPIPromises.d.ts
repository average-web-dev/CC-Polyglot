/** The `internal/pocket/promises` module: `internal/pocket` with every function returning a promise instead of blocking. */
interface PocketAPIPromises {
    /** Search the player's inventory for another upgrade, replacing the one in a slot with that item if found. */
    equip(side?: "top" | "bottom"): Promise<boolean>;
    /** Remove the upgrade in one of the pocket computer's slots. */
    unequip(side?: "top" | "bottom"): Promise<boolean>;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): Promise<PocketFacing>;
}
declare function require(id: "internal/pocket/promises"): PocketAPIPromises;
declare module "internal/pocket/promises" { const pocketPromises: PocketAPIPromises; export = pocketPromises; }
