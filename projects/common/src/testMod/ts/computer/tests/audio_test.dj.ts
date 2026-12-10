// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// dj with a music disc in the disk drive next to the computer.
import { spawnSync } from 'child_process';

function run(...args: string[]) {
    let result = spawnSync('/rom/lang/js/os/bin/dj', args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let play = run('play');
test.eq(0, play.status, play.err);
test.eq('Playing C418 - 13\n', play.out);
let stop = run('stop');
test.eq(0, stop.status, stop.err);
test.eq(2, run('play', 'a', 'b').status, 'usage');
test.eq('dj: nothing: No disk drive\n', run('stop', 'nothing').err);

export {};
