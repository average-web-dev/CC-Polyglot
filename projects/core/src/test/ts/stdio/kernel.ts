// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The kernel (Phase 18.1): `internal/kernel` behind the process table and the signals, and events between processes
// (system.emit across programs passes structured clones, within a program references). Run by StdioLibraryTest.

import * as prelude from './prelude';
import asyncMod from 'async';
import fs from 'fs';
import system, { Signal } from 'system';
import { spawn, type ChildProcess } from 'child_process';

const { eq, throws } = prelude;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

const kernel = requireInternal('internal/kernel') as KernelModule;

function waitExit(child: ChildProcess): number | null {
    return asyncMod.unwrap(new Promise<number | null>((resolve) => {
        if (child.exitCode !== null || child.signalCode !== null) resolve(child.exitCode);
        else child.on('exit', (code: number | null) => resolve(code));
    })) as number | null;
}

// ── The signal table is the kernel's, and system.Signal matches it ──────────────────────────────────────────────

let signals = kernel.signals();
eq(signals.map((s) => s.name + '=' + s.number).join(),
    Object.entries(Signal).map(([name, number]) => name + '=' + number).join(), 'system.Signal is the kernel\'s table');
eq(signals.filter((s) => !s.catchable).map((s) => s.name).join(), 'SIGKILL,SIGSTOP');
eq(signals.find((s) => s.name === 'SIGTERM')?.message, 'Terminated');
eq(kernel.signalOf(new Error('x')), undefined);
eq(throws(() => kernel.kill(1, 'SIGWINCH' as SignalName)).message, 'Unknown signal: SIGWINCH');

// ── The process table ─────────────────────────────────────────────────────────────────────────────────────────

eq(kernel.self(), 0, 'the test runs as the root process');
let root = kernel.info(0)!;
eq(Object.isFrozen(root), true, 'a frozen snapshot');
eq(Object.isFrozen(root.argv), true);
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
var shared = { list: [1, 2], bytes: new Uint8Array([7, 8]), when: new Date(5), map: new Map([['k', 'v']]) };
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

// The test emits to this program: it gets a copy too.
system.on('k_down', function (o) {
    o.mutated = true;
    check('down', o.value);
    fs.writeFileSync('/progs/emitter.out', results.join('\\n'));
    process.exit(0);
});
setTimeout(function () {}, 100000);
`);

let received: any[] = [];
system.on('k_cross' as any, (o: any) => {
    received.push(o);
    o.touched = true;
});

let child = spawn('/progs/emitter.js', [], { stdio: 'ignore' });
system.sleep(2);
eq(received.length, 1, 'one clonable event reached the test');
let copy = received[0];
eq(copy.list.join(), '1,2');
eq(copy.bytes instanceof Uint8Array && copy.bytes.join(), '7,8');
eq(copy.when instanceof Date && copy.when.getTime(), 5);
eq(copy.map instanceof Map && copy.map.get('k'), 'v');
eq(copy.self, copy, 'cycles survive the clone');

let down = { value: 'hello' };
system.emit('k_down' as any, down);
eq(waitExit(child), 0);
eq((down as any).mutated, undefined, 'the program changed its own copy');
eq(fs.readFileSync('/progs/emitter.out', 'utf8'),
    ['same=true', 'seen=true', 'untouched=true', 'function=DataCloneError', 'down=hello'].join('\n'));

// Within the root process the test's own listeners still get references.
let local = { n: 1 };
let gotLocal: unknown;
system.once('k_local' as any, (o: unknown) => { gotLocal = o; });
system.emit('k_local' as any, local);
eq(gotLocal, local, 'same process: by reference');

// system/promises.emit copies the same way.
let viaPromise: unknown;
system.once('k_local' as any, (o: unknown) => { viaPromise = o; });
asyncMod.unwrap((require('system/promises') as SystemModulePromises).emit('k_local' as any, local));
eq(viaPromise, local, 'system/promises.emit within a process: by reference');
