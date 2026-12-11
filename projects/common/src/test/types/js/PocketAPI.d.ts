interface PocketAPI {
    /** Search the player's inventory for another upgrade, replacing the existing one with that item if found. */
    equipBack(): boolean;
    /** Remove the pocket computer's current upgrade. */
    unequipBack(): boolean;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): PocketFacing;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/pocket"): PocketAPI;
declare module "internal/pocket" { const pocket: PocketAPI; export = pocket; }
