// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/gps/promises.ts — `gps/promises`: `locate` as a promise.

import { locate as locateInternal } from '/rom/lang/js/lib/internal/gps';
import type { Point } from '/rom/lang/js/lib/geometry';
import type { LocateOptions } from '/rom/lang/js/lib/gps';
import { validateNumber } from '/rom/lang/js/lib/internal/validators';

export { GPS_PORT } from '/rom/lang/js/lib/internal/gps';

export function locate(options: LocateOptions = {}): Promise<Point | null> {
    if (options.timeout !== undefined) validateNumber(options.timeout, 'options.timeout', 0);
    return locateInternal(options.timeout).then((result) => result.point);
}
