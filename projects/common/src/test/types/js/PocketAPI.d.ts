interface PocketAPI {
    /** Search the player's inventory for another upgrade, replacing the one in a slot with that item if found. */
    equip(side?: "top" | "bottom"): boolean;
    /** Remove the upgrade in one of the pocket computer's slots. */
    unequip(side?: "top" | "bottom"): boolean;
    /** Which way the pocket computer faces: the way its holder looks. */
    getFacing(): PocketFacing;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/pocket"): PocketAPI;
declare module "internal/pocket" { const pocket: PocketAPI; export = pocket; }
