// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { receive } from './lib';

process.stdout.write('ready\n');
receive();
setInterval(() => process.stdout.write('more\n'), 10);
