// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/gps.ts — positioning without satellites (M5, #70): `gps.locate()` asks the hosts around (computers with a
// known position that run the service `gps-host`, see the `gps` program) and returns where this computer's modem is
// from their distances, or null. It needs at least four hosts in range that do not lie in one plane (three can do if the
// computer is not on the other side of their plane); wireless modems only report distances within a dimension.

import { locate as locateInternal } from '/rom/lib/internal/gps';
import type { Point } from '/rom/lib/geometry';
import { unwrap } from 'async';
import { validateNumber } from '/rom/lib/internal/validators';

export { GPS_PORT } from '/rom/lib/internal/gps';

export interface LocateOptions {
    /** Seconds to wait for answers (config `gps.timeout`, 2). */
    timeout?: number;
}

export function locate(options: LocateOptions = {}): Point | null {
    if (options.timeout !== undefined) validateNumber(options.timeout, 'options.timeout', 0);
    return (unwrap(locateInternal(options.timeout)) as { point: Point | null }).point;
}
