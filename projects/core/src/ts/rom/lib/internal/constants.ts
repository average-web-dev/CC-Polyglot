// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/constants.ts — values the ROM shares between modules: the tick, native limits and the system's
// directories. No imports, so any ROM module (also the earliest ones the bios loads) can use it.

/** Milliseconds per game tick: timers, system.sleep and the event loop count in ticks. */
export const MS_PER_TICK = 50;

/** The longest timer delay in milliseconds (Node's TIMEOUT_MAX, a signed 32-bit int). */
export const TIMEOUT_MAX = 2147483647;

/** The largest Java int: the upper bound of native integer arguments. */
export const JAVA_INT_MAX = 2147483647;

/** The system's directories. */
export const Dir = Object.freeze({
    /** Configuration: config values, the hostname, hosts, service units. */
    ETC: '/etc',
    /** The device files (`/dev/monitor0`). */
    DEV: '/dev',
} as const);

/** The shell, as programs (child_process.exec, the OS's getty) run it. */
export const BASH = '/rom/bin/bash';
