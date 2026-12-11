// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { keepAlive } from './lib';

process.on('SIGTERM', () => {
    process.stdout.write('caught\n');
    process.exit(5);
});
keepAlive();
process.stdout.write('ready\n');
