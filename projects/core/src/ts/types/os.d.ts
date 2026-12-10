// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `os` — Node's os module for a CC computer (ROM module /rom/lang/js/lib/os). `os.run` is now `child_process.run`.

interface OsModule {
    /** The end-of-line marker (`'\n'`). */
    readonly EOL: string;
    /** The signals by name (`os.constants.signals.SIGTERM` is 15). */
    readonly constants: { readonly signals: SignalMap };
    /** The computer's name: its label, or `computer-<id>` if it has none. */
    hostname(): string;
    /** Seconds since the computer started. */
    uptime(): number;
    /** The platform, as `process.platform` reports it. */
    platform(): 'computercraft';
    /** The operating system's name: `'CC: Polyglot'`. */
    type(): string;
    /** The mod version (`''` if the host does not say). */
    release(): string;
    /** The full host string: mod and Minecraft version (`system.getHost()`). */
    version(): string;
    /** The CPU architecture: `'graaljs'`, the engine computers run JavaScript on. */
    arch(): string;
    /** `HOME` if set, otherwise `/`. */
    homedir(): string;
    /** `TMPDIR` if set, otherwise `/tmp`. */
    tmpdir(): string;
}

declare function require(id: "os"): OsModule;
declare function require(id: "node:os"): OsModule;
declare module "os" { const os: OsModule; export = os; }
declare module "node:os" { const os: OsModule; export = os; }
