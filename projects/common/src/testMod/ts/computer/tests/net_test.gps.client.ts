// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `gps locate` with four hosts returns the position of this computer's modem (4, 2, 4 in the structure's coordinates).
import { spawnSync } from 'child_process';
import asyncMod from 'async';

let output = '';
for (let attempt = 0; attempt < 20; attempt++) {
    let result = spawnSync('/rom/os/bin/gps', ['locate', '-t', '1'], { stdio: 'pipe' });
    if (result.status === 0) {
        output = result.stdout;
        break;
    }
    asyncMod.unwrap(new Promise((resolve) => setTimeout(resolve, 500)));
}
test.eq('4 2 4\n', output, 'the position');

export {};
