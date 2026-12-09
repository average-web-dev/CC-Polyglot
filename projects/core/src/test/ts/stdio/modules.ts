// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The module layout (#62, Phase 17.1): Node's `events`, `os` and `path`, the event bus in `system`, and the ROM
// wrappers around the native `internal/<name>` modules. Run by StdioLibraryTest.

import * as prelude from './prelude';
import EventEmitter, { once, on, errorMonitor } from 'events';
import os from 'os';
import path from 'path';
import system from 'system';
import fs from 'fs';

const eq = prelude.eq, throws = prelude.throws, matches = prelude.matches;

function same(actual: unknown, expected: unknown, message?: string): void {
    eq(JSON.stringify(actual), JSON.stringify(expected), message);
}

// ── events: Node's module, which is the EventEmitter class ─────────────────────────────────────────────────────────

eq(require('events'), EventEmitter, 'the module is the class');
eq(EventEmitter.EventEmitter, EventEmitter);
eq(require('node:events'), EventEmitter, 'node: prefix');

class Job extends EventEmitter {}
const job = new Job();
let seen: unknown[] = [];
job.on('done', (code: number) => seen.push(code));
eq(job.emit('done', 3), true);
same(seen, [3]);
eq(job.listenerCount('done'), 1);
eq(EventEmitter.listenerCount(job, 'done'), 1, 'static listenerCount');
eq(EventEmitter.getEventListeners(job, 'done').length, 1);

// errorMonitor sees errors first, without handling them.
let monitored: unknown[] = [];
job.on(errorMonitor, (err: Error) => monitored.push(err.message));
eq(throws(() => job.emit('error', new Error('boom'))).message, 'boom', 'unhandled error is thrown');
same(monitored, ['boom']);

// defaultMaxListeners.
eq(EventEmitter.defaultMaxListeners, 10);
eq(new EventEmitter().getMaxListeners(), 10);
EventEmitter.defaultMaxListeners = 20;
eq(new EventEmitter().getMaxListeners(), 20);
EventEmitter.defaultMaxListeners = 10;

// once(): a promise of the next event's arguments; 'error' rejects it.
const emitter = new EventEmitter();
const next = once(emitter, 'ready');
emitter.emit('ready', 1, 'a');
same((await next), [1, 'a']);
eq(emitter.listenerCount('ready'), 0, 'once removes its listener');
eq(emitter.listenerCount('error'), 0, '… and its error listener');

const failing = once(emitter, 'ready');
emitter.emit('error', new Error('bad'));
let failure: Error | undefined;
await failing.then(() => undefined, (e: Error) => { failure = e; });
eq(failure?.message, 'bad');

// on(): an async iterator of every event, queued while not consumed.
const lines = on(emitter, 'line');
emitter.emit('line', 'one');
emitter.emit('line', 'two');
same((await lines.next()), { value: ['one'], done: false });
same((await lines.next()), { value: ['two'], done: false });
const pending = lines.next();
emitter.emit('line', 'three');
same((await pending), { value: ['three'], done: false });
same((await lines.return!()), { done: true });
eq(emitter.listenerCount('line'), 0, 'return() removes the listener');

const collected = (await (async () => {
    let got: string[] = [];
    const source = new EventEmitter();
    setImmediate(() => { source.emit('item', 'x'); source.emit('item', 'y'); source.emit('end'); });
    const end = once(source, 'end');
    for await (const [item] of on(source, 'item')) {
        got.push(item);
        if (got.length === 2) break;
    }
    await end;
    return got;
})());
same(collected, ['x', 'y'], 'for await over on()');

// ── system: the computer's event bus ───────────────────────────────────────────────────────────────────────────────

let custom: unknown[] = [];
const onCustom = (a: unknown, b: unknown): void => { custom.push(a, b); };
eq(system.on('my_event', onCustom), system, 'on returns the module');
eq(system.listenerCount('my_event'), 1);
eq(system.emit('my_event', 1, 2), true, 'emit is synchronous');
same(custom, [1, 2]);
system.off('my_event', onCustom);
eq(system.emit('my_event', 3, 4), false, 'no listeners left');
eq(throws(() => system.emit('timer' as never, 1), 'ERR_RESERVED_EVENT').code, 'ERR_RESERVED_EVENT', 'native events are reserved');
throws(() => system.on('x', 'nope' as never), 'ERR_INVALID_ARG_TYPE');

// Native events arrive through system.on.
const timerId = system.startTimer(0);
const fired = (await new Promise<number>((resolve) => {
    const onTimer = (id: number): void => {
        if (id !== timerId) return;
        system.off('timer', onTimer);
        resolve(id);
    };
    system.on('timer', onTimer);
}));
eq(fired, timerId, 'timer event');

// processStart / processEnd are the bus events process_start / process_end.
let started = 0;
const onStart = (): void => { started++; };
system.on('processStart', onStart);
eq(system.listenerCount('process_start'), 1, 'same event under its bus name');
system.off('process_start', onStart);
eq(system.listenerCount('processStart'), 0);
system.on('processStart', onStart);
eq(system.emit('processStart' as never), true, 'emit maps the friendly name too');
eq(started, 1);
system.off('processStart', onStart);

eq(typeof require('system/promises').emit, 'function');

// ── os: Node's os ──────────────────────────────────────────────────────────────────────────────────────────────────

eq(os.EOL, '\n');
eq(os.platform(), process.platform);
eq(os.type(), 'CC: Rhino');
eq(os.arch(), 'rhino');
eq(os.homedir(), '/');
eq(os.tmpdir(), '/tmp');
eq(typeof os.uptime(), 'number');
eq(os.version(), system.getHost());
eq(os.constants.signals.SIGTERM, 15);
eq(os.hostname(), system.getComputerLabel() ?? 'computer-' + system.getComputerID());
system.setComputerLabel('box');
eq(os.hostname(), 'box', 'the label');
system.setComputerLabel(undefined);
eq('run' in os, false, 'run moved to child_process');

// ── path: Node's path (POSIX) ──────────────────────────────────────────────────────────────────────────────────────

eq(path.sep, '/');
eq(path.delimiter, ':');
eq(path.posix, path);
eq(path.join('/rom', 'bin', '../lib'), '/rom/lib');
eq(path.join('a', '', 'b/'), 'a/b/');
eq(path.join(), '.');
eq(path.normalize('/a//b/./c/..'), '/a/b');
eq(path.normalize('../a/../../b'), '../../b');
eq(path.normalize('/..'), '/');
eq(path.normalize(''), '.');
eq(path.isAbsolute('/a'), true);
eq(path.isAbsolute('a'), false);
eq(path.resolve('/a', 'b', '../c'), '/a/c');
eq(path.resolve('/a', '/b'), '/b');
eq(path.resolve('x'), path.join(process.cwd(), 'x'), 'against the working directory');
eq(path.relative('/a/b/c', '/a/d'), '../../d');
eq(path.relative('/a', '/a'), '');
eq(path.dirname('/a/b/'), '/a');
eq(path.dirname('/a'), '/');
eq(path.dirname('a'), '.');
eq(path.basename('/a/b.txt'), 'b.txt');
eq(path.basename('/a/b.txt', '.txt'), 'b');
eq(path.basename('/a/b/'), 'b');
eq(path.extname('b.tar.gz'), '.gz');
eq(path.extname('.profile'), '');
eq(path.extname('a.'), '.');
same(path.parse('/home/u/file.txt'), { root: '/', dir: '/home/u', base: 'file.txt', ext: '.txt', name: 'file' });
same(path.parse('file'), { root: '', dir: '', base: 'file', ext: '', name: 'file' });
eq(path.format({ root: '/', dir: '/home/u', base: 'file.txt' }), '/home/u/file.txt');
eq(path.format({ root: '/', name: 'file', ext: 'txt' }), '/file.txt');
throws(() => path.join('a', 1 as never), 'ERR_INVALID_ARG_TYPE');

// ── The wrappers ───────────────────────────────────────────────────────────────────────────────────────────────────

// Hardware modules only exist with their hardware.
for (const name of ['turtle', 'turtle/promises', 'pocket', 'commands', 'node:turtle']) {
    matches(throws(() => require(name)).message, new RegExp('MODULE_NOT_FOUND: ' + name), name);
}

// The native modules are meant for ROM library code, but every module may require them (Phase 18.3 dropped #78): the
// native functions that change other processes or the OS check the caller's rights instead (stdio/kernel.ts).
const natives = ['internal/fs', 'internal/fs/promises', 'internal/peripheral', 'internal/loop', 'internal/events',
    'internal/codec', 'internal/pty', 'internal/parallel', 'internal/async', 'internal/kernel'];
const globalRequires: [string, typeof require][] = [
    ['eval', (0, eval)('require') as typeof require],
    ['new Function', new Function('return require')() as typeof require],
    ['globalThis', (globalThis as unknown as { require: typeof require }).require],
];
for (const name of natives) {
    // Compared with ===: eq would print the modules, and a null-prototype object has no string form.
    eq(require(name) === requireInternal(name), true, name);
    eq(require.resolve(name), name, 'resolve ' + name);
    eq(require.uncached(name) === require(name), true, 'uncached ' + name);
    for (const [how, globalRequire] of globalRequires) eq(globalRequire(name) === require(name), true, how + ' require ' + name);
}
// A ROM library module runs afresh for require.uncached like any other module.
eq(require.uncached('/rom/lib/path') === require('path'), false, 'uncached ROM library module');
// The ROM's JS helpers under /rom/lib/internal are plain modules: programs may require them by path or, with /rom/lib
// on require.paths, by their bare name, as the ROM's programs do.
const program = require('/rom/lib/internal/program') as { keepAlive: unknown };
eq(typeof program.keepAlive, 'function', 'internal/program');
require.paths.push('/rom/lib');
eq(require('internal/program'), program, 'internal/program by its bare name');
require.paths.pop();
// ROM code finds programs by absolute path, also on a relative PATH: a bare `internal/loop` would be the native module.
fs.mkdirSync('/tmp/m1/internal', { recursive: true });
fs.writeFileSync('/tmp/m1/internal/loop.js', 'exports.command = 1;');
const paths = require('/rom/lib/internal/path') as {
    findProgram(name: string, path?: string, cwd?: string): string | undefined;
    resolveProgram(program: string, cwd: string, path?: string): string;
};
eq(paths.findProgram('loop', 'internal', '/tmp/m1'), '/tmp/m1/internal/loop', 'relative PATH entry');
matches(paths.resolveProgram('loop', '/tmp/m1', 'internal'), /^\/?tmp\/m1\/internal\/loop\.js$/, 'resolved on a relative PATH');
fs.rmSync('/tmp/m1', { recursive: true });

// The helper module compiled code shares with the ROM is frozen.
eq(Object.isFrozen(require('babel-helpers')), true, 'babel-helpers frozen');

// A native function checks its arguments. Rhino names the public module (not internal/<name>) where it can, but not
// inside async code, which this module's top level is (a top-level await); GraalJS's native errors name no function.
matches(throws(() => (system as any).startTimer('soon')).message, /^(system\.startTimer: )?bad argument #1\b/, 'native error');

// The promise flavours work through the wrappers.
eq(typeof (await require('fs/promises').readFile('/test.js', 'utf8')), 'string');
eq(require('fs/promises').constants.F_OK, 0);
eq(require('fs').constants, fs.constants);
eq(require('node:fs'), fs);

// The callback forms (Rhino: the native module's; GraalJS: built on the promise forms by the ROM's fs).
let calls: string[] = [];
await new Promise<void>((resolve) => fs.mkdir('/cb', { recursive: true }, (err) => { calls.push('mkdir ' + err); resolve(); }));
await new Promise<void>((resolve) => fs.writeFile('/cb/a.txt', 'hi', (err) => { calls.push('writeFile ' + err); resolve(); }));
await new Promise<void>((resolve) => fs.readFile('/cb/a.txt', 'utf8', (err, data) => { calls.push(`readFile ${err} ${data}`); resolve(); }));
await new Promise<void>((resolve) => fs.readFile('/cb/missing', (err) => { calls.push('missing ' + (err as { code?: string })?.code); resolve(); }));
await new Promise<void>((resolve) => fs.exists('/cb/a.txt', (exists) => { calls.push('exists ' + exists); resolve(); }));
eq(calls.join(), 'mkdir null,writeFile null,readFile null hi,missing ENOENT,exists true');
matches(throws(() => (fs.readFile as (path: string) => void)('/cb/a.txt')).message, /"cb" argument must be of type function/, 'no callback');
