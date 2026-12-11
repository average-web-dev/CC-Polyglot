// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { fail, reply } from './lib';

const attempts: Record<string, () => unknown> = {
    recursion: () => {
        const f = (): number => f() + 1;
        return f();
    },
    apply: () => Math.max.apply(null, new Array(500001)),
    'JSON.parse nested': () => JSON.parse('['.repeat(1e6) + ']'.repeat(1e6)),
};
for (const [name, attempt] of Object.entries(attempts)) {
    try {
        attempt();
        fail(name + ' was allowed');
    } catch (e) {
        if (!(e instanceof RangeError)) fail(name + ' failed with ' + String(e));
    }
}
reply('caught');
