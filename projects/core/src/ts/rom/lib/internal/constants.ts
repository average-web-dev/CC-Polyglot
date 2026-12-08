// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/constants.ts — values the ROM shares between modules: the system's directories. No
// imports, so any ROM module (also the earliest ones the bios loads) can use it.

/** The system's directories. */
export const Dir = Object.freeze({
    /** Configuration: config values, the hostname, hosts, service units. */
    ETC: '/etc',
    /** The device files (`/dev/monitor0`). */
    DEV: '/dev',
} as const);

/** The shell, as programs (child_process.exec, the OS's getty) run it. */
export const BASH = '/rom/bin/bash';
