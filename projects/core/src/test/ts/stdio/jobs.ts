// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The process model of M3 (#68): job stdio as pipes, signals with listeners and default actions, process groups,
// stopping and continuing a program, per-job environments. Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import system, { Signal } from 'system';
import { spawn, spawnSync, type ChildProcess } from 'child_process';
import { TTY } from 'tty';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

async function waitExit(child: ChildProcess): Promise<[number | null, string | null]> {
    return new Promise<[number | null, string | null]>((resolve) => {
        if (child.exitCode !== null || child.signalCode !== null) resolve([child.exitCode, child.signalCode]);
        else child.on('exit', (code: number | null, signal: string | null) => resolve([code, signal]));
    });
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
await waitExit(first);
eq((await waitExit(second)).join(), '0,');
await prelude.sleep(1);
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
await prelude.sleep(2);
eq(trap.kill('SIGUSR1'), true);
await prelude.sleep(2);
eq(fs.readFileSync('/jobs/usr1', 'utf8'), 'yes', 'a listener replaces the default action');
eq(system.process(trap.pid) !== undefined, true, 'still running after SIGUSR1');
trap.kill('SIGTERM');
eq((await waitExit(trap)).join(), '3,', 'the SIGTERM listener decided the exit code');
eq(fs.readFileSync('/jobs/trapped', 'utf8'), 'SIGTERM');

program('sleeper', `require('system').sleep(100000);`);
for (let [signal, code] of [['SIGHUP', 1], ['SIGQUIT', 3], ['SIGUSR2', 12]] as const) {
    let child = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
    await prelude.sleep(1);
    child.kill(signal);
    eq((await waitExit(child)).join(), ',' + signal, `${signal} ends the program by default`);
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
await prelude.sleep(4);
counter.kill('SIGSTOP');
await prelude.sleep(1);
eq(system.process(counter.pid)?.state, 'stopped');
let frozen = fs.readFileSync('/jobs/count', 'utf8');
await prelude.sleep(4);
eq(fs.readFileSync('/jobs/count', 'utf8'), frozen, 'a stopped program does not run');
counter.kill('SIGCONT');
await prelude.sleep(4);
eq(system.process(counter.pid)?.state, 'running');
eq(Number(fs.readFileSync('/jobs/count', 'utf8')) > Number(frozen), true, 'it runs again after SIGCONT');
counter.kill('SIGTERM');
eq((await waitExit(counter)).join(), ',SIGTERM');

// SIGTERM ends a stopped program too (it is continued to handle it).
let stopped = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
await prelude.sleep(1);
stopped.kill('SIGSTOP');
await prelude.sleep(1);
stopped.kill('SIGKILL');
eq((await waitExit(stopped)).join(), ',SIGKILL', 'SIGKILL ends a stopped program');

// ── Process groups and sessions ──────────────────────────────────────────────────

program('parent', `
const { spawn } = require('child_process');
spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
require('system').sleep(100000);`);
let leader = spawn('/jobs/parent.js', [], { stdio: 'ignore', detached: true });
await prelude.sleep(3);
let info = system.process(leader.pid)!;
eq(info.pgid, leader.pid, 'a detached child leads its own group');
eq(info.sid, leader.pid, 'and session');
eq(info.tty, null, 'without a controlling TTY');
let members = system.processes().filter((p) => p.pgid === leader.pid);
eq(members.length, 2, 'its child is in its group');
process.kill(-leader.pid, 'SIGTERM');
eq((await waitExit(leader)).join(), ',SIGTERM');
await prelude.sleep(2);
eq(system.processes().filter((p) => p.pgid === leader.pid).length, 0, 'kill(-pgid) ends the whole group');

let plain = spawn('/jobs/sleeper.js', [], { stdio: 'ignore' });
await prelude.sleep(1);
eq(system.process(plain.pid)?.pgid, system.process(0)?.pgid, 'a child stays in its parent\'s group');
plain.kill();
await waitExit(plain);

// A program that stops itself stops at once, not when it next waits.
program('selfstop', `
process.kill(process.pid, 'SIGSTOP');
require('fs').writeFileSync('/jobs/after-stop', 'yes');`);
let selfStop = spawn('/jobs/selfstop.js', [], { stdio: 'ignore' });
await prelude.sleep(3);
eq(system.process(selfStop.pid)?.state, 'stopped');
eq(fs.existsSync('/jobs/after-stop'), false, 'nothing after process.kill(self, SIGSTOP) ran');
selfStop.kill('SIGCONT');
eq((await waitExit(selfStop)).join(), '0,');
eq(fs.readFileSync('/jobs/after-stop', 'utf8'), 'yes');

// Stopping a program leaves a program it started in another group running (a child process is stopped on its own).
program('starter', `
const { spawn } = require('child_process');
let child = spawn('/jobs/counter.js', [], { stdio: 'ignore', detached: true });
require('fs').writeFileSync('/jobs/child-pid', String(child.pid));
setInterval(() => {}, 1000);`);
let starter = spawn('/jobs/starter.js', [], { stdio: 'ignore' });
await prelude.sleep(3);
let childPid = Number(fs.readFileSync('/jobs/child-pid', 'utf8'));
starter.kill('SIGSTOP');
await prelude.sleep(1);
let counted = Number(fs.readFileSync('/jobs/count', 'utf8'));
await prelude.sleep(4);
eq(system.process(childPid)?.state, 'running', 'the child is not stopped with its parent');
eq(Number(fs.readFileSync('/jobs/count', 'utf8')) > counted, true, 'and runs on');
process.kill(childPid, 'SIGSTOP');
await prelude.sleep(1);
eq(system.process(childPid)?.state, 'stopped');
process.kill(childPid, 'SIGCONT');
await prelude.sleep(1);
eq(system.process(childPid)?.state, 'running', 'SIGCONT continues the child');
process.kill(childPid, 'SIGTERM');
starter.kill('SIGKILL');
await waitExit(starter);

// ── TTY sessions ─────────────────────────────────────────────────────────────────

const internalTty = require('/rom/lib/internal/tty') as { foreground(tty: TTY): number | undefined };
let vt = new TTY(20, 5);
let firstOnTty = spawn('/jobs/sleeper.js', [], { stdio: vt });
await prelude.sleep(1);
eq(system.process(firstOnTty.pid)?.sid, firstOnTty.pid, 'a program on a free TTY leads a session there');
eq(internalTty.foreground(vt), firstOnTty.pid);
let second2 = spawn('/jobs/sleeper.js', [], { stdio: vt });
await prelude.sleep(1);
let secondInfo = system.process(second2.pid)!;
eq(secondInfo.sid, firstOnTty.pid, 'a second one joins the session that controls the TTY');
eq(secondInfo.pgid, second2.pid, 'as a process group of its own');
eq(internalTty.foreground(vt), firstOnTty.pid, 'and does not take the foreground');
second2.kill();
await waitExit(second2);
eq(internalTty.foreground(vt), firstOnTty.pid, 'the TTY is still controlled by the first session');
firstOnTty.kill();
await waitExit(firstOnTty);

// ── Back-pressure ────────────────────────────────────────────────────────────────

program('flood', `
let chunk = 'x'.repeat(16384);
let writes = 0, ok = true;
while (ok && writes < 100) { ok = process.stdout.write(chunk); writes++; }
process.stderr.write('full after ' + writes + ' ' + ok);
process.stdout.once('drain', () => process.stderr.write(' drained'));
for (let i = 0; i < 20; i++) process.stdout.write(chunk);`);
let flood = spawnSync('/jobs/flood.js', [], { stdio: 'pipe' });
eq(flood.status, 0, flood.stderr);
eq(/^full after \d+ false drained$/.test(flood.stderr), true, 'write() returns false on a full pipe, then drain: ' + flood.stderr);
eq(flood.stdout.length, 16384 * (Number(/after (\d+)/.exec(flood.stderr)![1]) + 20), 'a blocked writer waits, nothing is lost');

// One write of more than the pipe holds (beyond its four-fold limit too) waits in pieces instead of failing.
program('bigwrite', `
let size = process.stdout.pipe.getCapacity() * 6;
process.stdout.on('error', (error) => process.stderr.write(error.code));
process.stdout.write('y'.repeat(size));
process.stderr.write(String(size));`);
let big = spawnSync('/jobs/bigwrite.js', [], { stdio: 'pipe', maxBuffer: 1 << 24 });
eq(big.status, 0, big.stderr);
eq(/^\d+$/.test(big.stderr), true, 'no ENOBUFS: ' + big.stderr);
eq(big.stdout.length, Number(big.stderr), 'everything arrives');

let capped = spawnSync('/jobs/flood.js', [], { stdio: 'pipe', maxBuffer: 20000 });
eq((capped.error as any)?.code, 'ERR_CHILD_PROCESS_STDIO_MAXBUFFER', 'maxBuffer');
eq(capped.stdout.length <= 20000, true);
