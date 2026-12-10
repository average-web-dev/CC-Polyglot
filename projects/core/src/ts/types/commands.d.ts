// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `commands` — commands and the world on a command computer (ROM module /rom/lib/commands around the native
// `internal/commands`; only on command computers).

/**
 * The `commands` module. Exists only on command computers: on any other device `import` / `require('commands')`
 * throws an error with code `MODULE_NOT_FOUND`, so a program for any device loads it in a `try`.
 */
interface CommandsModule extends CommandAPI {}
interface CommandsModulePromises extends CommandAPIPromises {}

declare function require(id: "commands"): CommandsModule;
declare function require(id: "commands/promises"): CommandsModulePromises;
declare module "commands" {
    /** Only on command computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const commands: CommandsModule;
    export = commands;
}
declare module "commands/promises" {
    /** Only on command computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const commandsPromises: CommandsModulePromises;
    export = commandsPromises;
}
