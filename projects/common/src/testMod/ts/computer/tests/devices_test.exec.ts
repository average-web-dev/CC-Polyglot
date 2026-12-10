// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// commands and exec on a command computer.
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/lang/js/bin/command/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let list = run('commands', 'say');
test.eq(0, list.status, list.err);
test.eq('say\n', list.out);
test.assert(run('commands').out.split('\n').indexOf('time') >= 0, 'every command is listed');

let ok = run('exec', 'time', 'set', 'day');
test.eq(0, ok.status, ok.err);

let bad = run('exec', 'nosuchcommand');
test.eq(1, bad.status, 'a failing command exits with 1');
test.eq('exec: the command failed\n', bad.err);

test.eq(2, run('exec').status, 'usage');
// The turtle programs are not for this computer.
test.eq('go: requires a turtle\n', spawnSync('/rom/lang/js/bin/turtle/go', ['forward'], { stdio: 'pipe' }).stderr);

export {};
