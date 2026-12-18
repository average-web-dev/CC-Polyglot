// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/gps/promises.ts — `gps/promises`: `locate` as a promise.

import { locate as locateInternal } from '/rom/lib/internal/gps';
import type { Point } from '/rom/lib/geometry';
import type { LocateOptions } from '/rom/lib/gps';
import { validateNumber } from '/rom/lib/internal/validators';

export { CHANNEL_GPS } from '/rom/lib/internal/gps';

export function locate(options: LocateOptions = {}): Promise<Point | null> {
    if (options.timeout !== undefined) validateNumber(options.timeout, 'options.timeout', 0);
    return locateInternal(options.timeout).then((result) => result.point);
}
