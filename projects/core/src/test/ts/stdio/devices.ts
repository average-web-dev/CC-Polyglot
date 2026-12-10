// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The programs of the devices (M6) on a standard computer: they refuse with `prog: requires …` and exit code 1, the
// device directories are not on PATH, eject / umount need drives. Run by StdioLibraryTest.

import * as prelude from './prelude';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

function run(path: string, ...args: string[]): { status: number | null; err: string; out: string } {
    let result = spawnSync(path, args, { stdio: 'pipe', cwd: '/' });
    return { status: result.status, err: result.stderr, out: result.stdout };
}

for (let name of ['go', 'turn', 'refuel', 'tunnel', 'excavate', 'craft', 'dance']) {
    let args = ({ go: ['forward'], turn: ['left'], tunnel: ['3'], excavate: ['3'] } as Record<string, string[]>)[name] ?? [];
    let result = run('/rom/lang/js/bin/turtle/' + name, ...args);
    eq(result.err, `${name}: requires a turtle\n`, name);
    eq(result.status, 1, name + ' exit code');
}
for (let name of ['commands', 'exec']) {
    let result = run('/rom/lang/js/bin/command/' + name, 'say', 'x');
    eq(result.err, `${name}: requires a command computer\n`, name);
    eq(result.status, 1, name + ' exit code');
}
for (let name of ['equip', 'unequip']) {
    let result = run('/rom/lang/js/bin/' + name);
    eq(result.err, `${name}: requires a turtle or a pocket computer\n`, name);
    eq(result.status, 1, name + ' exit code');
}

// Usage errors are exit code 2, --help is exit code 0 (before the device is looked at).
eq(run('/rom/lang/js/bin/turtle/go').status, 2, 'go without arguments');
eq(run('/rom/lang/js/bin/turtle/go', 'sideways').status, 2, 'go with a wrong direction');
eq(run('/rom/lang/js/bin/turtle/tunnel', 'x').status, 2, 'tunnel with a wrong length');
eq(run('/rom/lang/js/bin/turtle/turn', '--help').status, 0, 'turn --help');
eq(run('/rom/lang/js/bin/turtle/turn', '--help').out.split('\n')[0], 'Usage: turn <direction> [count]');
eq(run('/rom/lang/js/bin/command/exec').status, 2, 'exec without a command');
// Only a first argument asks for help: the rest belongs to the command.
eq(run('/rom/lang/js/bin/command/exec', 'say', '-h').err, 'exec: requires a command computer\n', 'exec say -h is no help request');

// Neither on the default PATH of a standard computer.
eq(spawnSync('go', ['forward'], { stdio: 'pipe' }).error?.message, 'spawn go ENOENT', 'go is not on PATH');

// eject / umount: no drive
eq(run('/rom/lang/js/os/bin/eject').err, 'eject: no disk drive\n');
eq(run('/rom/lang/js/os/bin/eject', 'left').err, 'eject: left: No disk drive\n');
eq(run('/rom/lang/js/os/bin/umount', 'left').err, 'umount: left: Not a drive or a mount point\n');
eq(run('/rom/lang/js/os/bin/umount').status, 2, 'umount usage');

// PATH: the device directory only on its device, the games everywhere.
const { pathFor } = require('/rom/lang/js/lib/internal/path') as { pathFor(device: string): string };
eq(pathFor('turtle'), '/rom/lang/js/bin/turtle:/rom/lang/js/os/bin:/rom/lang/js/bin:/rom/lang/js/games');
eq(pathFor('command'), '/rom/lang/js/bin/command:/rom/lang/js/os/bin:/rom/lang/js/bin:/rom/lang/js/games');
eq(pathFor('standard'), '/rom/lang/js/os/bin:/rom/lang/js/bin:/rom/lang/js/games');
eq(pathFor('pocket'), '/rom/lang/js/os/bin:/rom/lang/js/bin:/rom/lang/js/games');
