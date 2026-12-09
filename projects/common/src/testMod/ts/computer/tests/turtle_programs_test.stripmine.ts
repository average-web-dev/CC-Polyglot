// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine --length 4 --tunnels 2: killed in the middle of the job (as a server stop would), then resumed; it ends
// back at the start with the three iron of the vein in the chest and forgets its state.
import fs from 'fs';
import system from 'system';
import { spawn, spawnSync } from 'child_process';

const ARGS = ['--length', '4', '--tunnels', '2', '--no-autostart'];

let child = spawn('/rom/bin/turtle/stripmine', ARGS, { stdio: 'pipe' });
system.sleep(300);
test.assert(child.exitCode === null && child.signalCode === null, 'the job is still running');
const ended = new Promise<void>((resolve) => child.once('exit', () => resolve()));
child.kill('SIGKILL');
// A blocking sleep would hold back the 'exit' event: wait for it.
await ended;
test.eq('SIGKILL', child.signalCode, 'the job ended by the signal');
test.assert(fs.existsSync('/var/lib/stripmine/state.json'), 'the job saved its state');

let again = spawnSync('/rom/bin/turtle/stripmine', ARGS, { stdio: 'pipe' });
test.eq(1, again.status, 'a new job is refused while one is unfinished');

let result = spawnSync('/rom/bin/turtle/stripmine', ['--resume'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.assert(/Done: 2 tunnels, \d+ ore blocks\n$/.test(result.stdout), result.stdout);
test.assert(!fs.existsSync('/var/lib/stripmine/state.json'), 'the finished job forgot its state');

export {};
