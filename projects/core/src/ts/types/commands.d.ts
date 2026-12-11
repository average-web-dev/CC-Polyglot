// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `commands` — commands and the world on a command computer (ROM module /rom/lib/commands around the native
// `internal/commands`; only on command computers).

/**
 * The `commands` module. Exists only on command computers: on any other device `import` / `require('commands')`
 * throws an error with code `MODULE_NOT_FOUND`, so a program for any device loads it in a `try`.
 */
interface CommandsModule extends CommandAPI {
    /** Run a command without waiting for it, like child_process's `spawn`: its output and end come as events. */
    spawn(command: string): CommandProcess;
    CommandProcess: { readonly prototype: CommandProcess };
}

/**
 * The error `exec` throws: `ERR_COMMAND_FAILED` when the command ran and failed (with its output),
 * `ERR_COMMANDS_DISABLED` when the server disabled command blocks.
 */
interface CommandError extends Error {
    code: "ERR_COMMAND_FAILED" | "ERR_COMMANDS_DISABLED";
    /** The command (ERR_COMMAND_FAILED only, as the fields below). */
    command: string;
    /** The command's messages, every line ending with a newline. */
    stdout: string;
    /** The command's error messages, in the same form. */
    stderr: string;
    /** 1, as the exit code of a failed program (`spawn`'s `exitCode`). */
    status: number;
    affected: number;
}

/** What a spawned command printed on one stream: its whole text as one 'data' chunk, then 'end'. */
interface CommandOutputStream {
    on(event: "data", listener: (chunk: string) => void): this;
    on(event: "end", listener: () => void): this;
    once(event: "data", listener: (chunk: string) => void): this;
    once(event: "end", listener: () => void): this;
    off(event: string, listener: (...args: any[]) => void): this;
}

/**
 * A command started with `spawn`, shaped like child_process's `ChildProcess`. A command runs completely within one
 * server tick, so its output arrives at once, followed by `'exit'` and `'close'` (code 0, or 1 when it failed).
 * `'error'` when it could not run at all (`ERR_COMMANDS_DISABLED`).
 */
interface CommandProcess {
    readonly command: string;
    readonly stdout: CommandOutputStream;
    readonly stderr: CommandOutputStream;
    exitCode: number | null;
    /** The number of objects the command affected, once it exited. */
    affected: number | null;
    on(event: "exit" | "close", listener: (code: number, signal: null) => void): this;
    on(event: "error", listener: (error: CommandError) => void): this;
    once(event: "exit" | "close", listener: (code: number, signal: null) => void): this;
    once(event: "error", listener: (error: CommandError) => void): this;
    off(event: string, listener: (...args: any[]) => void): this;
    emit(event: string, ...args: any[]): boolean;
}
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
