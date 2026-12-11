// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import kernel from 'internal/kernel';
import { fail, PARENT, reply } from './lib';

try {
    kernel.send(PARENT, () => 1);
    fail('a function was sent');
} catch (e) {
    if (!(e instanceof Error) || e.name !== 'DataCloneError') fail('refused with ' + String(e));
    reply('refused');
}
