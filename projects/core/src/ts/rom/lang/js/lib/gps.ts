// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/gps.ts — positioning without satellites (M5, #70): `locate()` (in `gps/promises`) asks the hosts around
// (computers with a known position that run the service `gps-host`, see the `gps` program) and resolves to where this
// computer's modem is from their distances, or null. It needs at least four hosts in range that do not lie in one plane (three can do if the
// computer is not on the other side of their plane); wireless modems only report distances within a dimension.

export { GPS_PORT } from '/rom/lang/js/lib/internal/gps';

export interface LocateOptions {
    /** Seconds to wait for answers (config `gps.timeout`, 2). */
    timeout?: number;
}
