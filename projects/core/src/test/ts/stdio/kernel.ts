// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The kernel (Phase 18.1): `internal/kernel` behind the process table and the signals, and events between processes
// (system.emit across programs passes structured clones, within a program references). Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import system, { Signal } from 'system';
import { spawn, type ChildProcess } from 'child_process';
import type { TTY } from 'tty';

const { eq, throws } = prelude;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

const kernel = requireInternal('internal/kernel') as KernelModule;
const GRAAL = kernel.engine() === 'graaljs';

async function waitExit(child: ChildProcess): Promise<number | null> {
    return new Promise<number | null>((resolve) => {
        if (child.exitCode !== null || child.signalCode !== null) resolve(child.exitCode);
        else child.on('exit', (code: number | null) => resolve(code));
    });
}

// ── The signal table is the kernel's, and system.Signal matches it ──────────────────────────────────────────────

let signals = kernel.signals();
eq(signals.map((s) => s.name + '=' + s.number).join(),
    Object.entries(Signal).map(([name, number]) => name + '=' + number).join(), 'system.Signal is the kernel\'s table');
eq(signals.filter((s) => !s.catchable).map((s) => s.name).join(), 'SIGKILL,SIGSTOP');
eq(signals.find((s) => s.name === 'SIGTERM')?.message, 'Terminated');
// Rhino's end signals are errors thrown in a job's thread; a GraalJS process ends instead.
if (!GRAAL) eq(kernel.signalOf(new Error('x')), undefined);
eq(throws(() => kernel.kill(1, 'SIGWINCH' as SignalName)).message, 'Unknown signal: SIGWINCH');

// ── The process table ─────────────────────────────────────────────────────────────────────────────────────────

eq(kernel.self(), 0, 'the test runs as the root process');
let root = kernel.info(0)!;
// A frozen snapshot on Rhino; GraalJS hands out a plain copy (decided in 18.7a).
if (!GRAAL) eq(Object.isFrozen(root), true, 'a frozen snapshot');
if (!GRAAL) eq(Object.isFrozen(root.argv), true);
eq(root.tty, null);
eq('service' in root, false, 'service only for services');
eq(kernel.kill(0, 'SIGKILL'), false, 'the root cannot be signalled');
eq(JSON.stringify(system.processes()), JSON.stringify(kernel.list()), 'system.processes() is the kernel\'s table');
eq(kernel.info(4242), undefined);
eq(kernel.pids().join(), kernel.list().map((p) => p.pid).join());

// ── Events between processes ──────────────────────────────────────────────────────────────────────────────────

fs.mkdirSync('/progs', { recursive: true });
fs.writeFileSync('/progs/emitter.js', `
var system = require('system');
var fs = require('fs');
var results = [];
function check(name, value) { results.push(name + '=' + value); }

// Within the program: the listener gets the emitter's own object.
var mine = { n: 1 };
system.on('k_same', function (o) { o.seen = true; check('same', o === mine); });
system.emit('k_same', mine);
check('seen', mine.seen === true);

// To another program (the test, pid 0): a copy, made before any listener runs.
var shared = { list: [1, 2, null], bytes: new Uint8Array([7, 8]), when: new Date(5), map: new Map([['k', 'v']]), none: null };
shared.self = shared;
system.emit('k_cross', shared);
check('untouched', shared.touched === undefined);

// What cannot be cloned throws at the emitter, as postMessage does.
try {
    system.emit('k_cross', { f: function () {} });
    check('function', 'no error');
} catch (e) {
    check('function', e.name);
}

// A value that cannot be cloned throws before any listener is taken: the test's once listener stays.
try {
    system.emit('k_once', { f: function () {} });
    check('once', 'no error');
} catch (e) {
    check('once', e.name);
}
system.emit('k_once', { n: 2 });

// system/promises.emit clones first too: no listener ran, not even this program's own.
var ownRan = false;
system.on('k_promised', function () { ownRan = true; });
// A plain CommonJS program (no top-level await): the promise is chained.
require('system/promises').emit('k_promised', { f: function () {} }).then(function () {
    check('promised', 'no error');
}, function (e) {
    check('promised', e.name);
}).then(function () {
    check('ownRan', ownRan);

    // The test emits to this program: it gets a copy too.
    system.on('k_down', function (o) {
        o.mutated = true;
        check('down', o.value);
        fs.writeFileSync('/progs/emitter.out', results.join('\\n'));
        process.exit(0);
    });
    system.emit('k_ready');
});
setTimeout(function () {}, 100000);
`);

let received: any[] = [];
system.on('k_cross' as any, (o: any) => {
    received.push(o);
    o.touched = true;
});

let onceGot: any[] = [];
system.once('k_once' as any, (o: any) => { onceGot.push(o); });
let promised = 0;
system.on('k_promised' as any, () => { promised++; });

let ready = false;
system.on('k_ready' as any, () => { ready = true; });
let child = spawn('/progs/emitter.js', [], { stdio: 'ignore' });
await prelude.until(() => ready);
eq(received.length, 1, 'one clonable event reached the test');
let copy = received[0];
eq(copy.list.length, 3);
eq(copy.list[2], null, 'null stays null in a clone');
eq(copy.none, null, 'a property holding null stays');
eq(copy.bytes instanceof Uint8Array && copy.bytes.join(), '7,8');
// Between GraalJS processes a clone goes through Java tables: a Date or Map arrives as a plain object (Phase 19's
// value model; decided in 18.7a).
if (!GRAAL) {
    eq(copy.when instanceof Date && copy.when.getTime(), 5);
    eq(copy.map instanceof Map && copy.map.get('k'), 'v');
}
eq(copy.self, copy, 'cycles survive the clone');

let down = { value: 'hello' };
system.emit('k_down' as any, down);
eq((await waitExit(child)), 0);
eq((down as any).mutated, undefined, 'the program changed its own copy');
eq(fs.readFileSync('/progs/emitter.out', 'utf8'),
    ['same=true', 'seen=true', 'untouched=true', 'function=DataCloneError', 'once=DataCloneError',
        'promised=DataCloneError', 'ownRan=false', 'down=hello'].join('\n'));
eq(onceGot.length, 1, 'a once listener survives a failed clone');
eq(onceGot[0]?.n, 2);
eq(promised, 0, 'no listener ran for the failed system/promises.emit');

// Within the root process the test's own listeners still get references.
let local = { n: 1 };
let gotLocal: unknown;
system.once('k_local' as any, (o: unknown) => { gotLocal = o; });
system.emit('k_local' as any, local);
eq(gotLocal, local, 'same process: by reference');

// system/promises.emit copies the same way.
let viaPromise: unknown;
system.once('k_local' as any, (o: unknown) => { viaPromise = o; });
await (require('system/promises') as SystemModulePromises).emit('k_local' as any, local);
eq(viaPromise, local, 'system/promises.emit within a process: by reference');

// ── Exit listeners of a stopped program that is killed ───────────────────────────────────────────────────────────

// They run (and may block) although the program was stopped; the job ends with the signal's code.
fs.writeFileSync('/progs/stopped.js', `
var system = require('system');
var fs = require('fs');
process.on('exit', function (code) {
    system.sleep(1);
    fs.writeFileSync('/progs/stopped.out', String(code));
});
setTimeout(function () {}, 100000);
`);
let stoppedChild = spawn('/progs/stopped.js', [], { stdio: 'ignore' });
await prelude.sleep(1);
stoppedChild.kill('SIGSTOP');
eq(system.process(stoppedChild.pid!)?.state, 'stopped');
stoppedChild.kill('SIGTERM');
eq((await waitExit(stoppedChild)), null);
eq(stoppedChild.signalCode, 'SIGTERM');
eq(fs.readFileSync('/progs/stopped.out', 'utf8'), '143', 'the exit listener ran to its end');
eq(system.process(stoppedChild.pid!), undefined);

// ── A job that never started gives up what it took ────────────────────────────────────────────────────────────

interface UnstartedJob { id: number; pgid: number }
const jobs = require('/rom/lib/internal/tty') as {
    createVirtual(): TTY;
    ttyStdio(tty: TTY): unknown;
    createJob(stdio: unknown, argv: string[], cwd: string, options: { session: { tty: TTY } }): UnstartedJob;
    discardJob(job: UnstartedJob): void;
};
let virtual = jobs.createVirtual();
let id = virtual.handle.getId();
let unstarted = jobs.createJob(jobs.ttyStdio(virtual), ['bash', '/progs/never.js'], '/', { session: { tty: virtual } });
eq(kernel.foreground(id), unstarted.pgid, 'its new session controls the TTY');
jobs.discardJob(unstarted);
eq(kernel.foreground(id), undefined, 'discarded: the TTY is free again');
eq(kernel.pids().includes(unstarted.id), false);

// ── Every program may require internal/kernel (#78 is gone): the kernel checks the caller's rights ─────────────────

fs.writeFileSync('/progs/intruder.js', `
var kernel = require('internal/kernel');
var peripheral = require('internal/peripheral');
var fs = require('fs');
var results = [];
function attempt(label, fn) {
    try { fn(); results.push(label + ' ok'); } catch (e) { results.push(label + ' ' + e.code); }
}
attempt('setCwd of the root', function () { kernel.setCwd(0, '/tmp'); });
attempt('exit of the parent', function () { kernel.exit(process.ppid); });
attempt('own cwd', function () { kernel.setCwd(process.pid, '/'); });
attempt('handleSignals', function () { kernel.handleSignals(); });
attempt('setDeviceFile', function () { peripheral.setDeviceFile('monitor9', '{}'); });
attempt('removeDeviceFile', function () { peripheral.removeDeviceFile('monitor0'); });
fs.writeFileSync('/progs/intruder.out', results.join(','));
`);
let intruder = spawn('/progs/intruder.js', [], { stdio: 'ignore' });
eq((await waitExit(intruder)), 0);
eq(fs.readFileSync('/progs/intruder.out', 'utf8'), [
    'setCwd of the root EPERM', 'exit of the parent EPERM', 'own cwd ok', 'handleSignals EPERM', 'setDeviceFile EPERM',
    'removeDeviceFile EPERM',
].join(','));
eq(kernel.info(0)?.cwd, '/', 'the root is untouched');
