// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Services (#68): units in /etc/services, the service module, restart policies, logs and systemctl. Run by
// StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import system from 'system';
import service from 'service';
import servicePromises from 'service/promises';
import { spawn } from 'child_process';

const eq = prelude.eq;

/** The message of the error `promise` rejects with, or ''. */
async function rejectsMessage(promise: Promise<unknown>): Promise<string> {
    try {
        await promise;
        return '';
    } catch (e: any) {
        return String(e?.message ?? e);
    }
}

function throwsMessage(fn: () => unknown): string {
    try {
        fn();
        return '';
    } catch (e: any) {
        return String(e?.message ?? e);
    }
}

/** Wait (a tick at a time, at most `ticks`) until `done()`. */
async function waitFor(done: () => boolean, ticks = 100): Promise<boolean> {
    for (let i = 0; i < ticks && !done(); i++) await prelude.sleep(1);
    return done();
}

fs.mkdirSync('/srv', { recursive: true });

// A service that logs, answers reload and saves on stop.
fs.writeFileSync('/srv/beacon.js', `
const service = require('service');
const fs = require('fs');
console.log('beacon up as ' + service.current() + ', tty ' + process.stdout.isTTY);
console.error('to stderr');
service.on('reload', () => console.log('reloaded'));
service.on('stop', () => { fs.writeFileSync('/srv/saved', 'yes'); });
setInterval(() => {}, 1000);`);

eq(service.register({ name: 'beacon', exec: ['/srv/beacon.js'], description: 'A beacon' }), 'beacon');
eq(fs.existsSync('/etc/services/beacon.json'), true, 'register writes the unit');
let unit = JSON.parse(fs.readFileSync('/etc/services/beacon.json', 'utf8') as string);
eq(unit.enabled, true, 'registered units are enabled');

eq(service.status('beacon').state, 'inactive');
await servicePromises.start('beacon');
let status = service.status('beacon');
eq(status.state, 'running');
eq(typeof status.pid, 'number');
eq(status.description, 'A beacon');
eq(status.unit.restart, 'no', 'defaults are filled in');
let info = system.process(status.pid!)!;
eq(info.service, 'beacon', 'ps shows the service');
eq(info.tty, null, 'a service has no controlling TTY');
eq(info.sid, status.pid, 'it leads its own session');

eq(await waitFor(() => service.logs('beacon').some((line) => line === 'to stderr')), true, 'stdout and stderr go to the log');
let lines = service.logs('beacon');
eq(lines.indexOf('beacon up as beacon, tty false') >= 0, true, 'service.current(), no TTY: ' + lines.join('|'));
eq(lines.some((line) => /^== .* started/.test(line)), true, 'lifecycle lines: ' + lines.join('|'));
eq(service.logs('beacon', 1).length, 1);

await servicePromises.reload('beacon');
eq(await waitFor(() => service.logs('beacon').indexOf('reloaded') >= 0), true, 'reload sends SIGHUP');
eq(service.status('beacon').state, 'running', 'reload does not end it');

let pid = status.pid;
await servicePromises.restart('beacon');
eq(service.status('beacon').state, 'running');
eq(service.status('beacon').pid !== pid, true, 'restart starts a new process');
eq(fs.readFileSync('/srv/saved', 'utf8'), 'yes', 'the stop listeners ran');
fs.rmSync('/srv/saved');
// The new process must have run its top level (registered its stop listener) before it is stopped.
const ups = (): number => service.logs('beacon').filter((line) => line.startsWith('beacon up')).length;
eq(await waitFor(() => ups() >= 2), true, 'the restarted beacon is up');

await servicePromises.stop('beacon');
eq(service.status('beacon').state, 'inactive');
eq(service.status('beacon').pid, null);
eq(system.process(pid!), undefined);
eq(fs.readFileSync('/srv/saved', 'utf8'), 'yes', 'stop ran the stop listeners before the end');

// reload needs a SIGHUP listener.
fs.writeFileSync('/srv/plain.js', `setInterval(() => {}, 1000);`);
service.register({ name: 'plain', exec: '/srv/plain.js', enabled: false });
eq(service.status('plain').enabled, false);
await servicePromises.start('plain');
eq(await rejectsMessage(servicePromises.reload('plain')), 'plain does not support reload');
await servicePromises.stop('plain');

// on-failure: restarted with back-off, then given up.
fs.writeFileSync('/srv/crash.js', `require('fs').appendFileSync('/srv/crashes', 'x'); process.exit(2);`);
service.register({ name: 'crash', exec: ['/srv/crash.js'], restart: 'on-failure', restartDelay: 0.05, restartLimit: 2 });
await servicePromises.start('crash');
eq(await waitFor(() => service.status('crash').state === 'failed', 200), true, 'gives up: ' + service.status('crash').state);
eq(fs.readFileSync('/srv/crashes', 'utf8'), 'xxx', 'the first run and two restarts');
eq(service.status('crash').restarts, 2);
eq(service.status('crash').exitCode, 2);

// A program that ends with 0 is not restarted on-failure.
fs.writeFileSync('/srv/once.js', `console.log('done');`);
service.register({ name: 'once', exec: ['/srv/once.js'], restart: 'on-failure' });
await servicePromises.start('once');
eq(await waitFor(() => service.status('once').state === 'inactive'), true);
eq(service.status('once').exitCode, 0);

// type 'notify': start() returns once the service called ready().
fs.writeFileSync('/srv/slow.js', `
setTimeout(() => { require('fs').writeFileSync('/srv/ready', 'yes'); require('service').ready(); }, 100);
setInterval(() => {}, 1000);`);
service.register({ name: 'slow', exec: ['/srv/slow.js'], type: 'notify' });
await servicePromises.start('slow');
eq(fs.existsSync('/srv/ready'), true, 'start waited for ready()');
eq(service.status('slow').state, 'running');

// service/promises.
await servicePromises.stop('slow');
eq(service.status('slow').state, 'inactive');

// Unknown and broken units.
eq(throwsMessage(() => service.status('nope')), 'Unit nope not found');
fs.writeFileSync('/etc/services/broken.json', '{ "exec": 3 }');
eq(await rejectsMessage(servicePromises.start('broken')), 'unit broken: exec must be an array of strings');
fs.rmSync('/etc/services/broken.json');

// devices: a unit for other kinds of computer is not started here (the test runs on a standard computer).
service.register({ name: 'turtle-only', exec: ['/srv/plain.js'], devices: ['turtle'] });
eq(await rejectsMessage(servicePromises.start('turtle-only')), 'unit turtle-only: runs only on turtle computers');
service.register({ name: 'here', exec: ['/srv/plain.js'], devices: ['standard', 'pocket'], enabled: false });
await servicePromises.start('here');
eq(service.status('here').state, 'running', 'its devices name this kind');
await servicePromises.stop('here');
fs.writeFileSync('/etc/services/oven.json', '{ "exec": "/srv/plain.js", "devices": ["oven"] }');
eq(await rejectsMessage(servicePromises.start('oven')),
    'unit oven: devices: unknown kind oven (standard, turtle, pocket, command)');
for (let name of ['turtle-only', 'here', 'oven']) fs.rmSync(`/etc/services/${name}.json`);

// systemctl: a program, which uses the blocking functions of `service`. The test does not wait for it with spawnSync,
// as the manager runs in its own process (the root) on GraalJS.
function systemctl(...args: string[]): Promise<{ status: number | null; out: string; err: string }> {
    return new Promise((resolve) => {
        let child = spawn('/rom/os/bin/systemctl.js', args, { stdio: 'pipe', cwd: '/srv' });
        let out = '', err = '';
        child.stdout!.on('data', (chunk: string) => { out += chunk; });
        child.stderr!.on('data', (chunk: string) => { err += chunk; });
        child.on('close', (code: number | null) => resolve({ status: code, out, err }));
    });
}

let listed = (await systemctl('list'));
eq(listed.status, 0);
eq(/^beacon +inactive +enabled +- +A beacon$/m.test(listed.out), true, 'list: ' + listed.out);
eq((await systemctl('start', 'beacon')).status, 0);
let shown = (await systemctl('status', 'beacon'));
eq(/Active: running since/.test(shown.out) && /PID: \d+/.test(shown.out), true, 'status: ' + shown.out);
eq(shown.out.indexOf('beacon up as beacon') >= 0, true, 'status shows the last log lines');
eq((await systemctl('stop', 'beacon')).status, 0);
eq(service.status('beacon').state, 'inactive');
eq((await systemctl('disable', 'beacon')).out, 'Disabled beacon\n');
eq(service.status('beacon').enabled, false);

fs.writeFileSync('/srv/tool.js', `console.log('tool ' + process.argv.slice(2).join(' '));`);
let created = (await systemctl('enable', 'tool.js', '--restart=no', '--now', '--', '-x', 'y'));
eq(created.status, 0, created.err);
eq(created.out, 'Created /etc/services/tool.json\n');
let toolUnit = JSON.parse(fs.readFileSync('/etc/services/tool.json', 'utf8') as string);
eq(toolUnit.exec.join(' '), '/srv/tool.js -x y');
eq(await waitFor(() => service.logs('tool').indexOf('tool -x y') >= 0), true, 'enable --now started it');
eq((await systemctl('logs', '-n', '1', 'tool')).out.length > 0, true);
eq((await systemctl('start', 'nope')).err, 'systemctl: nope: Unit nope not found\n');
eq((await systemctl('start', 'nope')).status, 1);
eq((await systemctl('frobnicate')).status, 2, 'usage');
service.unregister('tool');
eq(fs.existsSync('/etc/services/tool.json'), false, 'unregister deletes the unit');
