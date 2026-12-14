## Functions

Generated from the declarations of the native module `internal/pocket`.

- `equip(side?: "top" | "bottom"): boolean`: Search the player's inventory for another upgrade, replacing the one in a slot with that item if found.
- `unequip(side?: "top" | "bottom"): boolean`: Remove the upgrade in one of the pocket computer's slots.
- `getFacing(): PocketFacing`: Which way the pocket computer faces: the way its holder looks.
- `inspect(): PocketTargetDetail | null`: What the player carrying the pocket computer looks at: the block or entity under their crosshair, within their reach, as they see it.
- `registerAction(action: number, label: string, options?: PocketActionOptions): void`: Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process.
- `unregisterAction(action: number): boolean`: Give up an action key the calling process holds, as a normal registration or a fallback.
- `getActions(): PocketActionRegistration[]`: The registered action keys, by action: for each, the normal registration and the fallback, if there are any.
- `getEnergy(): number`: The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots (energy tools do not count).
- `getEnergyCapacity(): number`: The most energy the pocket computer can carry: the summed capacity of its batteries.
