// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance/promises';
import system from 'system';
import { keepAlive } from './lib';

let ended = 0;
system.on('alarm', async (id: number) => {
    process.stdout.write(`start ${id}\n`);
    await conformance.delay(String(id));
    process.stdout.write(`end ${id}\n`);
    if (++ended === 2) process.exit(0);
});
keepAlive();
process.stdout.write('listening\n');
