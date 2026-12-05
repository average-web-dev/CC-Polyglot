// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/program.ts — what programs share: reporting errors (`prog: message`, exit code 1; 2 for a wrong
// command line), `--help`, and refusing to run on the wrong kind of device.

/** Print `prog: message` on stderr and set the exit code (1: the work failed, 2: the command line is wrong). */
export function fail(program: string, message: string, code: 1 | 2 = 1): void {
    console.error(`${program}: ${message}`);
    process.exitCode = code;
}

/** Print the usage text on stderr and set exit code 2. */
export function usageError(usage: string, message?: string, program?: string): void {
    if (message !== undefined && program !== undefined) console.error(`${program}: ${message}`);
    console.error(usage);
    process.exitCode = 2;
}

/** True (and the usage printed) when the arguments ask for help. */
export function wantsHelp(args: string[], usage: string): boolean {
    if (!args.includes('--help') && !args.includes('-h')) return false;
    console.log(usage);
    return true;
}

/** The `turtle` module, or undefined (reported as `prog: requires a turtle`) on any other device. */
export function requireTurtle(program: string): TurtleModule | undefined {
    try {
        return require('turtle');
    } catch {
        fail(program, 'requires a turtle');
        return undefined;
    }
}

/** The `commands` module, or undefined (reported as `prog: requires a command computer`). */
export function requireCommands(program: string): CommandsModule | undefined {
    try {
        return require('commands');
    } catch {
        fail(program, 'requires a command computer');
        return undefined;
    }
}

/** Parse a positive integer argument, or undefined. */
export function parseCount(text: string | undefined): number | undefined {
    if (text === undefined || !/^\d+$/.test(text)) return undefined;
    let n = Number(text);
    return n >= 1 ? n : undefined;
}
