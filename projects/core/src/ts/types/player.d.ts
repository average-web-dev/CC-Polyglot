// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `player` — the player carrying a pocket computer (ROM module /rom/lib/player around the native `internal/player`;
// only on pocket computers).

/**
 * The `player` module. Exists only on pocket computers: on any other device `import` / `require('player')`
 * throws an error with code `MODULE_NOT_FOUND`, so a program for any device loads it in a `try`.
 */
interface PlayerModule extends PlayerAPI {}
interface PlayerModulePromises extends PlayerAPIPromises {}

declare function require(id: "player"): PlayerModule;
declare function require(id: "player/promises"): PlayerModulePromises;
declare module "player" {
    /** Only on pocket computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const player: PlayerModule;
    export = player;
}
declare module "player/promises" {
    /** Only on pocket computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const playerPromises: PlayerModulePromises;
    export = playerPromises;
}
