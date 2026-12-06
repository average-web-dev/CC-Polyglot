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
import asyncMod from 'async';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

function throwsMessage(fn: () => unknown): string {
    try {
        fn();
        return '';
    } catch (e: any) {
        return String(e?.message ?? e);
    }
}

/** Wait (a tick at a time, at most `ticks`) until `done()`. */
function waitFor(done: () => boolean, ticks = 100): boolean {
    for (let i = 0; i < ticks && !done(); i++) system.sleep(1);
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
service.start('beacon');
let status = service.status('beacon');
eq(status.state, 'running');
eq(typeof status.pid, 'number');
eq(status.description, 'A beacon');
eq(status.unit.restart, 'no', 'defaults are filled in');
let info = system.process(status.pid!)!;
eq(info.service, 'beacon', 'ps shows the service');
eq(info.tty, null, 'a service has no controlling TTY');
eq(info.sid, status.pid, 'it leads its own session');

eq(waitFor(() => service.logs('beacon').some((line) => line === 'to stderr')), true, 'stdout and stderr go to the log');
let lines = service.logs('beacon');
eq(lines.indexOf('beacon up as beacon, tty false') >= 0, true, 'service.current(), no TTY: ' + lines.join('|'));
eq(lines.some((line) => /^== .* started/.test(line)), true, 'lifecycle lines: ' + lines.join('|'));
eq(service.logs('beacon', 1).length, 1);

service.reload('beacon');
eq(waitFor(() => service.logs('beacon').indexOf('reloaded') >= 0), true, 'reload sends SIGHUP');
eq(service.status('beacon').state, 'running', 'reload does not end it');

let pid = status.pid;
service.restart('beacon');
eq(service.status('beacon').state, 'running');
eq(service.status('beacon').pid !== pid, true, 'restart starts a new process');
eq(fs.readFileSync('/srv/saved', 'utf8'), 'yes', 'the stop listeners ran');
fs.rmSync('/srv/saved');

service.stop('beacon');
eq(service.status('beacon').state, 'inactive');
eq(service.status('beacon').pid, null);
eq(system.process(pid!), undefined);
eq(fs.readFileSync('/srv/saved', 'utf8'), 'yes', 'stop ran the stop listeners before the end');

// reload needs a SIGHUP listener.
fs.writeFileSync('/srv/plain.js', `setInterval(() => {}, 1000);`);
service.register({ name: 'plain', exec: '/srv/plain.js', enabled: false });
eq(service.status('plain').enabled, false);
service.start('plain');
eq(throwsMessage(() => service.reload('plain')), 'plain does not support reload');
service.stop('plain');

// on-failure: restarted with back-off, then given up.
fs.writeFileSync('/srv/crash.js', `require('fs').appendFileSync('/srv/crashes', 'x'); process.exit(2);`);
service.register({ name: 'crash', exec: ['/srv/crash.js'], restart: 'on-failure', restartDelay: 0.05, restartLimit: 2 });
service.start('crash');
eq(waitFor(() => service.status('crash').state === 'failed', 200), true, 'gives up: ' + service.status('crash').state);
eq(fs.readFileSync('/srv/crashes', 'utf8'), 'xxx', 'the first run and two restarts');
eq(service.status('crash').restarts, 2);
eq(service.status('crash').exitCode, 2);

// A program that ends with 0 is not restarted on-failure.
fs.writeFileSync('/srv/once.js', `console.log('done');`);
service.register({ name: 'once', exec: ['/srv/once.js'], restart: 'on-failure' });
service.start('once');
eq(waitFor(() => service.status('once').state === 'inactive'), true);
eq(service.status('once').exitCode, 0);

// type 'notify': start() returns once the service called ready().
fs.writeFileSync('/srv/slow.js', `
setTimeout(() => { require('fs').writeFileSync('/srv/ready', 'yes'); require('service').ready(); }, 100);
setInterval(() => {}, 1000);`);
service.register({ name: 'slow', exec: ['/srv/slow.js'], type: 'notify' });
service.start('slow');
eq(fs.existsSync('/srv/ready'), true, 'start waited for ready()');
eq(service.status('slow').state, 'running');

// service/promises.
asyncMod.unwrap(servicePromises.stop('slow'));
eq(service.status('slow').state, 'inactive');

// Unknown and broken units.
eq(throwsMessage(() => service.status('nope')), 'Unit nope not found');
fs.writeFileSync('/etc/services/broken.json', '{ "exec": 3 }');
eq(throwsMessage(() => service.start('broken')), 'unit broken: exec must be an array of strings');
fs.rmSync('/etc/services/broken.json');

// systemctl.
function systemctl(...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/os/bin/systemctl.js', args, { stdio: 'pipe', cwd: '/srv' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let listed = systemctl('list');
eq(listed.status, 0);
eq(/^beacon +inactive +enabled +- +A beacon$/m.test(listed.out), true, 'list: ' + listed.out);
eq(systemctl('start', 'beacon').status, 0);
let shown = systemctl('status', 'beacon');
eq(/Active: running since/.test(shown.out) && /PID: \d+/.test(shown.out), true, 'status: ' + shown.out);
eq(shown.out.indexOf('beacon up as beacon') >= 0, true, 'status shows the last log lines');
eq(systemctl('stop', 'beacon').status, 0);
eq(service.status('beacon').state, 'inactive');
eq(systemctl('disable', 'beacon').out, 'Disabled beacon\n');
eq(service.status('beacon').enabled, false);

fs.writeFileSync('/srv/tool.js', `console.log('tool ' + process.argv.slice(2).join(' '));`);
let created = systemctl('enable', 'tool.js', '--restart=no', '--now', '--', '-x', 'y');
eq(created.status, 0, created.err);
eq(created.out, 'Created /etc/services/tool.json\n');
let toolUnit = JSON.parse(fs.readFileSync('/etc/services/tool.json', 'utf8') as string);
eq(toolUnit.exec.join(' '), '/srv/tool.js -x y');
eq(waitFor(() => service.logs('tool').indexOf('tool -x y') >= 0), true, 'enable --now started it');
eq(systemctl('logs', '-n', '1', 'tool').out.length > 0, true);
eq(systemctl('start', 'nope').err, 'systemctl: nope: Unit nope not found\n');
eq(systemctl('start', 'nope').status, 1);
eq(systemctl('frobnicate').status, 2, 'usage');
service.unregister('tool');
eq(fs.existsSync('/etc/services/tool.json'), false, 'unregister deletes the unit');
