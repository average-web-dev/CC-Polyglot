// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `commands` — commands and the world on a command computer (ROM module /rom/lang/js/lib/commands around the native
// `internal/commands`; only on command computers).

interface CommandsModule extends CommandAPI {}
interface CommandsModulePromises extends CommandAPIPromises {}

declare function require(id: "commands"): CommandsModule;
declare function require(id: "commands/promises"): CommandsModulePromises;
declare module "commands" { const commands: CommandsModule; export = commands; }
declare module "commands/promises" { const commandsPromises: CommandsModulePromises; export = commandsPromises; }
