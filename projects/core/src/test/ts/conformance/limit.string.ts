// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { args, fail, reply } from './lib';

const max = Number(args()[0]);
try {
    'x'.repeat(max + 1);
    fail('a longer string was allowed');
} catch (e) {
    if (!(e instanceof RangeError)) fail('failed with ' + String(e));
}
// Doubling concatenation reaches the limit too.
try {
    let s = 'x';
    for (;;) s += s;
} catch (e) {
    if (!(e instanceof RangeError)) fail('doubling failed with ' + String(e));
}
reply('caught');
