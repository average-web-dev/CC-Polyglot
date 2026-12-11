// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import system from 'system';
import { keepAlive, reply } from './lib';

system.on('alarm', id => {
    reply(id);
    process.exit(0);
});
keepAlive();
process.stdout.write('listening\n');
