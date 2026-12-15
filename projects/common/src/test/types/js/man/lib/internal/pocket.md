## Functions

Generated from the declarations of the native module `internal/pocket`.

- `equipModule(slot?: number): string`: Plug a module in: search the player's inventory for an item that is one (a modem, a speaker, a compass, or any item that holds items, fluids or energy: a shulker box, a tank, a battery), starting from the selected slot, then the offhand.
- `unequipModule(name: string): boolean`: Take a module out, by its device name, into the player's inventory (dropped if it is full).
- `unequipModule(slot: number): boolean`: Take the module in a module slot out into the player's inventory (dropped if it is full).
- `getModules(): PocketModuleInfo[]`: The pocket computer's modules, by slot; empty slots are left out.
- `getFacing(): PocketFacing`: Which way the pocket computer faces: the way its holder looks.
- `registerAction(action: number, label: string, options?: PocketActionOptions): void`: Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process.
- `unregisterAction(action: number): boolean`: Give up an action key the calling process holds, as a normal registration or a fallback.
- `getActions(): PocketActionRegistration[]`: The registered action keys, by action: for each, the normal registration and the fallback, if there are any.
- `getEnergy(): number`: The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots (energy tools do not count).
- `getEnergyCapacity(): number`: The most energy the pocket computer can carry: the summed capacity of its batteries.
