// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/os.ts — Node's `os` module, for a CC computer.
//
//   os.hostname()        the computer's label, or "computer-<id>" without one
//   os.uptime()          seconds since the computer started
//   os.type() / os.release() / os.version()   "CC: Rhino", the mod version, the full host string
//   os.platform()        "computercraft" (process.platform)
//   os.EOL, os.homedir(), os.tmpdir(), os.constants.signals
//
// Running a program and waiting for it (formerly `os.run`) is `child_process.run`.

import system from 'system';
import * as env from '/rom/lib/env';

/** The end-of-line marker. */
export const EOL = '\n';

/** The operating system's constants: the signals by name (`os.constants.signals.SIGTERM` is 15). */
export const constants = Object.freeze({ signals: system.Signal });

/** The computer's name: its label, or `computer-<id>` if it has none. */
export function hostname(): string {
    return system.getComputerLabel() ?? `computer-${system.getComputerID()}`;
}

/** Seconds since the computer started. */
export function uptime(): number {
    return system.clock();
}

/** The platform, as `process.platform` reports it. */
export function platform(): 'computercraft' {
    return 'computercraft';
}

/** The operating system's name (as `uname -s`). */
export function type(): string {
    return 'CC: Rhino';
}

/** The operating system's release: the mod version (`''` if the host does not say). */
export function release(): string {
    return /^CC: Rhino (\S+)/.exec(system.getHost())?.[1] ?? '';
}

/** The full version string of the host (`system.getHost()`: mod and Minecraft version). */
export function version(): string {
    return system.getHost();
}

/** The CPU architecture: computers run JavaScript on Rhino. */
export function arch(): string {
    return 'rhino';
}

/** The home directory: `HOME` if set, otherwise `/`. */
export function homedir(): string {
    return env.get('HOME') ?? '/';
}

/** The directory for temporary files: `TMPDIR` if set, otherwise `/tmp`. */
export function tmpdir(): string {
    return env.get('TMPDIR') ?? '/tmp';
}

// The exports implement the module's public type (types/os.d.ts).
type Exports<T extends OsModule> = T;
type _Exports = Exports<typeof import('/rom/lib/os')>;
