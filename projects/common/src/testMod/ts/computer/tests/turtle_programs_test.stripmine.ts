// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine --length 4 --tunnels 2: killed in the middle of the job (as a server stop would), then resumed; it ends
// back at the start with the three iron of the vein in the chest and forgets its state.
import fs from 'fs';
import systemPromises from 'system/promises';
import { spawn, spawnSync } from 'child_process';

const ARGS = ['--length', '4', '--tunnels', '2', '--no-autostart'];

// Wait for 'exit' rather than poll: a blocking sleep would keep the child's statuses from arriving.
let child = spawn('/rom/bin/turtle/stripmine', ARGS, { stdio: 'pipe' });
let exited = new Promise<string | null>((resolve) => child.on('exit', (_code: number | null, signal: string | null) => resolve(signal)));
await systemPromises.sleep(300);
test.assert(child.exitCode === null && child.signalCode === null, 'the job is still running');
child.kill('SIGKILL');
test.eq('SIGKILL', await exited, 'the job ended by the signal');
// The turtle still carries out a command the job queued (after the animation of the one before), while inspect and
// getEnergy answer at once: let it finish, as it would before a server stop.
await systemPromises.sleep(20);
test.assert(fs.existsSync('/var/lib/stripmine/state.json'), 'the job saved its state');

let again = spawnSync('/rom/bin/turtle/stripmine', ARGS, { stdio: 'pipe' });
test.eq(1, again.status, 'a new job is refused while one is unfinished');

// Where the job was killed, for the message of a failed resume.
let killedAt = fs.readFileSync('/var/lib/stripmine/state.json', 'utf8');
let result = spawnSync('/rom/bin/turtle/stripmine', ['--resume'], { stdio: 'pipe' });
test.eq(0, result.status, `${result.stderr}${result.stdout}killed at: ${killedAt}`);
test.assert(/Done: 2 tunnels, \d+ ore blocks\n$/.test(result.stdout), result.stdout);
test.assert(!fs.existsSync('/var/lib/stripmine/state.json'), 'the finished job forgot its state');

export {};
