// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/dns/promises.ts — `dns/promises` (`dns.promises`): the lookup as a promise.

import { normalize, resolve, result } from '/rom/lang/js/lib/internal/lookup';
import type { LookupAddress, LookupOptions } from '/rom/lang/js/lib/internal/lookup';

export function lookup(hostname: string, options?: LookupOptions | number): Promise<LookupAddress | LookupAddress[]> {
    let normalized = normalize(options);
    return resolve(hostname, normalized).then((ids) => normalized.all === true ? ids.map(result) : result(ids[0]));
}
