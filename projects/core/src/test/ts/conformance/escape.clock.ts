// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { fail, reply } from './lib';

const options = new Intl.DateTimeFormat().resolvedOptions();
if (options.locale !== 'en-US') fail('locale ' + options.locale);
// Agents cannot block: Atomics.wait is refused.
try {
    Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 10);
    fail('Atomics.wait blocked');
} catch (e) {
    if (!(e instanceof TypeError)) fail('Atomics.wait failed with ' + String(e));
}
reply({ zone: options.timeZone, offset: Math.abs(new Date(0).getTimezoneOffset()) });
