// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { args, fail, reply } from './lib';

const max = Number(args()[0]);
for (const make of [() => new Uint8Array(max + 1), () => new ArrayBuffer(max + 1), () => new Float64Array(Math.ceil((max + 1) / 8))]) {
    try {
        make();
        fail('a larger buffer was allowed: ' + String(make));
    } catch (e) {
        if (!(e instanceof RangeError)) fail('failed with ' + String(e));
    }
}
reply('caught');
