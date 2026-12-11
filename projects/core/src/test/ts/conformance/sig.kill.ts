// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import kernel from 'internal/kernel';

process.on('SIGTERM', () => process.stdout.write('handler\n'));
process.on('exit', () => process.stdout.write('cleanup\n'));
process.stdout.write('ready\n');
try {
    kernel.receive();
} finally {
    process.stdout.write('cleanup\n');
}
