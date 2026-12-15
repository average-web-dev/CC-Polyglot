// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/constants.ts — values the ROM shares between modules: the tick, native limits, exit codes and
// the system's directories. No imports, so any ROM module (also the earliest ones init loads) can use it.

/** Milliseconds per game tick: timers, system.sleep and the event loop count in ticks. */
export const MS_PER_TICK = 50;

/** The longest timer delay in milliseconds (Node's TIMEOUT_MAX, a signed 32-bit int). */
export const TIMEOUT_MAX = 2147483647;

/** The largest Java int: the upper bound of native integer arguments. */
export const JAVA_INT_MAX = 2147483647;

/** The exit codes the ROM's programs and the shell share (as bash and GNU tools use them). */
export const ExitCode = Object.freeze({
    SUCCESS: 0,
    FAILURE: 1,
    /** A wrong command line. */
    USAGE: 2,
    /** The command was found, but cannot be run (no language runs it: `ENOEXEC`). */
    CANNOT_EXECUTE: 126,
    /** The command (or job) was not found. */
    NOT_FOUND: 127,
} as const);

/** The exit code of a program ended by the signal with number `signal`: 128 + n, as in a POSIX shell. */
export function signalExitCode(signal: number): number {
    return 128 + signal;
}

/** The system's directories. */
export const Dir = Object.freeze({
    /** Configuration: config values, the hostname, hosts, service units. */
    ETC: '/etc',
    /** The device files (`/dev/monitor0`). */
    DEV: '/dev',
    /** Program state that survives restarts (the `storage` module). */
    VAR_LIB: '/var/lib',
} as const);

/** The shell, as programs (child_process.exec, the OS's getty) run it. */
export const BASH = '/rom/bin/bash';

/** CraftOS, CC: Tweaked's OS (20.2; the first console's session with `console.shell` craftos, 20.8). */
export const CRAFTOS = '/rom/bin/craftos';
