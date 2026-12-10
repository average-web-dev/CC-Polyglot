// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A client that is not in the plane of the first three hosts (its modem is at 6, 4, 4): the first three hosts give two
// mirrored answers, the fourth one decides.
import { spawnSync } from 'child_process';

let output = '';
for (let attempt = 0; attempt < 20; attempt++) {
    let result = spawnSync('/rom/lang/js/os/bin/gps', ['locate', '-t', '1'], { stdio: 'pipe' });
    if (result.status === 0) {
        output = result.stdout;
        break;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
}
test.eq('6 4 4\n', output, 'the position');

export {};
