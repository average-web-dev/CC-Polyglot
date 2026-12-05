// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The process model of M3 (#68): job stdio as pipes, signals with listeners and default actions, process groups,
// stopping and continuing a program, per-job environments. Run by StdioLibraryTest.

import * as prelude from './prelude';
import asyncMod from 'async';
import fs from 'fs';
import system, { Signal } from 'system';
import { spawn, spawnSync, type ChildProcess } from 'child_process';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

function waitExit(child: ChildProcess): [number | null, string | null] {
    return asyncMod.unwrap(new Promise<[number | null, string | null]>((resolve) => {
        if (child.exitCode !== null || child.signalCode !== null) resolve([child.exitCode, child.signalCode]);
        else child.on('exit', (code: number | null, signal: string | null) => resolve([code, signal]));
    })) as [number | null, string | null];
}

fs.mkdirSync('/jobs', { recursive: true });
const program = (name: string, source: string) => fs.writeFileSync(`/jobs/${name}.js`, source);

// ── Pipes ────────────────────────────────────────────────────────────────────────

program('istty', `
process.stdout.write(process.stdin.isTTY + ',' + process.stdout.isTTY + ',' + process.stderr.isTTY + ','
    + require('tty').isatty(1));`);
eq(spawnSync('/jobs/istty.js', [], { stdio: 'pipe' }).stdout, 'false,false,false,false', 'a piped child sees no TTY');
eq(spawnSync('/jobs/istty.js', [], { stdio: ['pipe', 'pipe', 'inherit'] }).stdout, 'false,false,true,false',
    'stdio per stream');

program('upper', `
let text = '';
process.stdin.on('data', (chunk) => { text += chunk; });
process.stdin.on('end', () => process.stdout.write(text.toUpperCase()));`);
let upper = spawnSync('/jobs/upper.js', [], { stdio: 'pipe', input: 'abc\ndef' });
eq(upper.status, 0);
eq(upper.stdout, 'ABC\nDEF', 'input goes through the pipe, then its end');

// A child's stdout piped into another child's stdin.
program('emit', `process.stdout.write('one two');`);
let first = spawn('/jobs/emit.js', [], { stdio: ['ignore', 'pipe', 'inherit'] });
let second = spawn('/jobs/upper.js', [], { stdio: [first.stdout, 'pipe', 'inherit'] });
let piped = '';
second.stdout!.on('data', (chunk: string) => { piped += chunk; });
waitExit(first);
eq(waitExit(second).join(), '0,');
system.sleep(1);
eq(piped, 'ONE TWO', 'a pipeline');

// 'ignore': input ends at once, output is dropped.
eq(spawnSync('/jobs/upper.js', [], { stdio: 'ignore' }).stdout, '');

// ── Environment ──────────────────────────────────────────────────────────────────

program('env', `
process.stdout.write(String(process.env.GREETING));
process.env.GREETING = 'changed';`);
eq(spawnSync('/jobs/env.js', [], { stdio: 'pipe', env: { GREETING: 'hi' } }).stdout, 'hi', 'options.env');
eq(process.env.GREETING, undefined, 'the child\'s env is its own');

// ── Signals ──────────────────────────────────────────────────────────────────────

program('trap', `
const fs = require('fs');
process.on('SIGTERM', (signal) => {
    fs.writeFileSync('/jobs/trapped', signal);
    process.exit(3);
});
process.on('SIGUSR1', () => fs.writeFileSync('/jobs/usr1', 'yes'));
setInterval(() => {}, 1000);`);
let trap = spawn('/jobs/trap.js', [], { stdio: 'ignore' });
system.sleep(2);
eq(trap.kill('SIGUSR1'), true);
system.sleep(2);
eq(fs.readFileSync('/jobs/usr1', 'utf8'), 'yes', 'a listener replaces the default action');
eq(system.process(trap.pid) !== undefined, true, 'still running after SIGUSR1');
trap.kill('SIGTERM');
eq(waitExit(trap).join(), '3,', 'the SIGTERM listener decided the exit code');
eq(fs.readFileSync('/jobs/trapped', 'utf8'), 'SIGTERM');

program('sleeper', `require('system').sleep(100000);`);
for (let [signal, code] of [['SIGHUP', 1], ['SIGQUIT', 3], ['SIGUSR2', 12]] as const) {
    let child = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
    system.sleep(1);
    child.kill(signal);
    eq(waitExit(child).join(), ',' + signal, `${signal} ends the program by default`);
    eq(Signal[signal], code);
}

let threw = '';
try {
    process.on('SIGKILL' as any, () => {});
} catch (e: any) {
    threw = e.code;
}
eq(threw, 'EINVAL', 'SIGKILL cannot be listened to');

// ── Stop and continue ────────────────────────────────────────────────────────────

program('counter', `
let n = 0;
setInterval(() => require('fs').writeFileSync('/jobs/count', String(++n)), 50);`);
let counter = spawn('/jobs/counter.js', [], { stdio: 'ignore' });
system.sleep(4);
counter.kill('SIGSTOP');
system.sleep(1);
eq(system.process(counter.pid)?.state, 'stopped');
let frozen = fs.readFileSync('/jobs/count', 'utf8');
system.sleep(4);
eq(fs.readFileSync('/jobs/count', 'utf8'), frozen, 'a stopped program does not run');
counter.kill('SIGCONT');
system.sleep(4);
eq(system.process(counter.pid)?.state, 'running');
eq(Number(fs.readFileSync('/jobs/count', 'utf8')) > Number(frozen), true, 'it runs again after SIGCONT');
counter.kill('SIGTERM');
eq(waitExit(counter).join(), ',SIGTERM');

// SIGTERM ends a stopped program too (it is continued to handle it).
let stopped = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
system.sleep(1);
stopped.kill('SIGSTOP');
system.sleep(1);
stopped.kill('SIGKILL');
eq(waitExit(stopped).join(), ',SIGKILL', 'SIGKILL ends a stopped program');

// ── Process groups and sessions ──────────────────────────────────────────────────

program('parent', `
const { spawn } = require('child_process');
spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
require('system').sleep(100000);`);
let leader = spawn('/jobs/parent.js', [], { stdio: 'ignore', detached: true });
system.sleep(3);
let info = system.process(leader.pid)!;
eq(info.pgid, leader.pid, 'a detached child leads its own group');
eq(info.sid, leader.pid, 'and session');
eq(info.tty, null, 'without a controlling TTY');
let members = system.processes().filter((p) => p.pgid === leader.pid);
eq(members.length, 2, 'its child is in its group');
process.kill(-leader.pid, 'SIGTERM');
eq(waitExit(leader).join(), ',SIGTERM');
system.sleep(2);
eq(system.processes().filter((p) => p.pgid === leader.pid).length, 0, 'kill(-pgid) ends the whole group');

let plain = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
system.sleep(1);
eq(system.process(plain.pid)?.pgid, system.process(0)?.pgid, 'a child stays in its parent\'s group');
plain.kill();
waitExit(plain);
