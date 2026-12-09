// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The storage module (#95): values replaced atomically, what a restart between the write and the rename leaves,
// journals with a limit, the lock between processes, and storage/promises. Run by StdioLibraryTest.

import * as prelude from './prelude';
import storage from 'storage';
import storagePromises from 'storage/promises';
import fs from 'fs';
import system from 'system';
import { spawn } from 'child_process';

const { eq, throws, rejects } = prelude;

function text(file: string): string | undefined {
    try { return fs.readFileSync(file, 'utf8'); } catch { return undefined; }
}

function exited(child: ChildProcess): Promise<number | null> {
    return new Promise((resolve) => {
        if (child.exitCode !== null || child.signalCode !== null) resolve(child.exitCode);
        else child.on('exit', (code: number | null) => resolve(code));
    });
}

// ── names ───────────────────────────────────────────────────────────────────────────────────────────────────────────

eq(storage.DIR, '/var/lib');
eq(storage.open('demo/state').path, '/var/lib/demo/state.json', 'a relative name goes under /var/lib');
eq(storage.open('/home/x/state.json').path, '/home/x/state.json', 'an absolute path stays');
eq(storage.journal('demo/log').path, '/var/lib/demo/log.log');
for (let bad of ['', '../etc/x', 'a//b', './a', 'a/', '/']) {
    throws(() => storage.open(bad), 'ERR_INVALID_ARG_VALUE', `name ${JSON.stringify(bad)}`);
}
throws(() => storage.open(1 as unknown as string), 'ERR_INVALID_ARG_TYPE');
throws(() => storage.open('x', { indent: -1 }), 'ERR_OUT_OF_RANGE');

// ── values ──────────────────────────────────────────────────────────────────────────────────────────────────────────

{
    let state = storage.open<{ n: number; tags?: string[] }>('demo/state');
    eq(state.get(), undefined, 'nothing stored yet');
    state.set({ n: 1 });
    eq(state.get()!.n, 1);
    eq(text('/var/lib/demo/state.json'), '{"n":1}\n', 'one line of JSON, the directory created');
    eq(fs.existsSync('/var/lib/demo/.state.json.tmp'), false, 'the replacement was renamed over the file');
    state.set({ n: 2, tags: ['a'] });
    eq(state.get()!.tags![0], 'a');
    throws(() => storage.open('demo/fn').set((() => 1) as never), 'ERR_INVALID_ARG_TYPE', 'not a JSON value');
    throws(() => storage.open('demo/fn').set(undefined as never), 'ERR_INVALID_ARG_TYPE');
    state.delete();
    eq(state.get(), undefined);
    eq(fs.existsSync('/var/lib/demo/state.json'), false);
    state.delete();

    let pretty = storage.open('/etc/pretty.json', { indent: 2 });
    pretty.set({ a: 1 });
    eq(text('/etc/pretty.json'), '{\n  "a": 1\n}\n', 'indented');
}

// ── a restart between the write and the rename ──────────────────────────────────────────────────────────────────────
// set() writes .<base>.tmp completely and renames it over the file; renaming over a file deletes it first. A restart
// can leave: the old file and a complete replacement, only the replacement (inside the rename), or the old file and a
// half-written replacement. These are the files it leaves.

{
    let file = '/var/lib/crash/state.json';
    let temp = '/var/lib/crash/.state.json.tmp';
    let state = storage.open<{ v: number }>('crash/state');
    state.set({ v: 1 });

    fs.writeFileSync(temp, '{"v":2}\n');
    eq(state.get()!.v, 1, 'the old file and a complete replacement: the old value (the save had not finished)');

    fs.rmSync(file);
    eq(state.get()!.v, 2, 'only the replacement (the restart came inside the rename): the new value');

    fs.writeFileSync(temp, '{"v":');
    eq(state.get(), undefined, 'only a half-written replacement: no value (there never was a complete one)');

    fs.writeFileSync(file, '{"v":1}\n');
    eq(state.get()!.v, 1, 'the old file and a half-written replacement: the old value');

    fs.writeFileSync(file, '{"v":');
    fs.writeFileSync(temp, '{"v":3}\n');
    eq(state.get()!.v, 3, 'a damaged file falls back to a complete replacement');

    fs.rmSync(temp);
    let error = throws(() => state.get(), 'ERR_STORAGE_INVALID', 'a damaged file with nothing to fall back to');
    eq((error as any).path, file);
    eq(error.name, 'StorageError');
    eq(error instanceof storage.StorageError, true);

    fs.writeFileSync(temp, 'garbage');
    state.set({ v: 4 });
    eq(state.get()!.v, 4, 'the next save replaces a left-over replacement');
    eq(fs.existsSync(temp), false);
    eq(text(file), '{"v":4}\n');

    fs.writeFileSync(temp, '{"v":5}\n');
    state.delete();
    eq(fs.existsSync(temp), false, 'delete() removes a left-over replacement too');
    eq(state.get(), undefined);
}

// ── update and lock ─────────────────────────────────────────────────────────────────────────────────────────────────

{
    let counter = storage.open<number>('demo/counter');
    eq(counter.update((n) => (n ?? 0) + 1), 1);
    eq(counter.update((n) => (n ?? 0) + 1), 2);
    eq(counter.get(), 2);
    eq(fs.existsSync('/var/lib/demo/.counter.json.lock'), false, 'the lock is released');

    throws(() => counter.update(() => { throw Object.assign(new Error('no'), { code: 'MINE' }); }), 'MINE');
    eq(counter.get(), 2, 'a failing fn changes nothing');
    eq(fs.existsSync('/var/lib/demo/.counter.json.lock'), false, 'and releases the lock');

    throws(() => counter.update((() => Promise.resolve(3)) as never), 'ERR_INVALID_ARG_TYPE', 'a promise needs storage/promises');
    eq(counter.get(), 2);
    throws(() => counter.update(1 as never), 'ERR_INVALID_ARG_TYPE');

    eq(counter.update(() => undefined), undefined, 'undefined deletes');
    eq(fs.existsSync('/var/lib/demo/counter.json'), false);

    let seen = '';
    let result = storage.lock('demo/counter', () => {
        seen = text('/var/lib/demo/.counter.json.lock')!;
        counter.update(() => 7);
        return 'done';
    });
    eq(result, 'done', 'lock returns what fn returns');
    eq(JSON.parse(seen).pid, process.pid, 'the lock file names the holder');
    eq(JSON.parse(seen).startTime, system.process(process.pid)!.startTime);
    eq(counter.get(), 7, 'the holder may take the lock again');

    // An abandoned lock: its process is gone, or a pid reused with another start time, or never written completely.
    let lockFile = '/var/lib/demo/.counter.json.lock';
    fs.writeFileSync(lockFile, JSON.stringify({ pid: 999, startTime: 1 }));
    eq(counter.update((n) => n! + 1), 8, 'a lock whose process has ended is free');
    fs.writeFileSync(lockFile, JSON.stringify({ pid: process.pid, startTime: system.process(process.pid)!.startTime }));
    eq(counter.update((n) => n! + 1), 9, 'a lock naming this process that it does not hold is left over');

    // A lock held by a live process.
    fs.writeFileSync('/sleeper.js', `require('system').sleep(100000);`);
    let sleeper = spawn('/sleeper.js');
    let info = system.process(sleeper.pid!)!;
    fs.writeFileSync(lockFile, JSON.stringify({ pid: info.pid, startTime: info.startTime }));
    let locked = throws(() => counter.update((n) => n! + 1, { timeout: 0 }), 'ERR_STORAGE_LOCKED', 'held by a live process');
    eq(locked.message, `/var/lib/demo/counter.json is locked by process ${info.pid}`);
    throws(() => storage.lock('demo/counter', () => 1, { timeout: 100 }), 'ERR_STORAGE_LOCKED', 'waits, then gives up');
    eq(counter.get(), 9);
    fs.writeFileSync(lockFile, JSON.stringify({ pid: info.pid, startTime: info.startTime + 1 }));
    eq(counter.update((n) => n! + 1), 10, 'the same pid with another start time: a reused pid, abandoned');
    fs.writeFileSync(lockFile, JSON.stringify({ pid: info.pid, startTime: info.startTime }));
    sleeper.kill();
    await exited(sleeper);
    eq(counter.update((n) => n! + 1), 11, 'free once the holder has ended');
    eq(fs.existsSync(lockFile), false);
    throws(() => storage.lock('demo/counter', 1 as never), 'ERR_INVALID_ARG_TYPE');
}

// ── journals ────────────────────────────────────────────────────────────────────────────────────────────────────────

{
    let log = storage.journal('/home/test/.history', { limit: 4 });
    eq(log.limit, 4);
    eq(log.read().length, 0, 'no file: no entries');
    log.append('a', 'b');
    log.append('c');
    eq(log.read().join(','), 'a,b,c');
    eq(text('/home/test/.history'), 'a\nb\nc\n', 'one line per entry');
    throws(() => log.append('two\nlines'), 'ERR_INVALID_ARG_VALUE', 'a text entry is one line');
    throws(() => log.append(1 as never), 'ERR_INVALID_ARG_TYPE');
    log.append('d', 'e');
    eq(log.read().join(','), 'b,c,d,e', 'read keeps the newest `limit`');
    eq(text('/home/test/.history'), 'a\nb\nc\nd\ne\n', 'the file may grow 25 % past the limit');
    log.append('f');
    eq(text('/home/test/.history'), 'c\nd\ne\nf\n', 'then an append cuts it back to the limit');
    eq(fs.existsSync('/home/test/..history.lock'), false, 'the lock is released');

    // Appends from another handle (another shell) count when this one cuts.
    let other = storage.journal('/home/test/.history', { limit: 4 });
    other.append('g');
    log.append('h');
    eq(log.read().join(','), 'e,f,g,h');

    log.rewrite(['x', 'y']);
    eq(text('/home/test/.history'), 'x\ny\n');
    log.rewrite(['1', '2', '3', '4', '5', '6']);
    eq(text('/home/test/.history'), '3\n4\n5\n6\n', 'rewrite keeps the newest `limit` too');
    throws(() => log.rewrite('x' as never), 'ERR_INVALID_ARG_TYPE');

    // A restart during a cut: the replacement is complete but was not renamed (the file was already deleted).
    fs.rmSync('/home/test/.history');
    fs.writeFileSync('/home/test/..history.tmp', 'p\nq\n');
    eq(log.read().join(','), 'p,q', 'read falls back to the replacement');
    log.append('r');
    eq(text('/home/test/.history'), 'p\nq\nr\n', 'an append first puts the replacement in place');
    eq(fs.existsSync('/home/test/..history.tmp'), false);

    log.clear();
    eq(fs.existsSync('/home/test/.history'), false);
    eq(log.read().length, 0);

    let none = storage.journal('demo/none', { limit: 0 });
    none.append('a');
    eq(none.read().length, 0, 'limit 0 keeps nothing');

    let moves = storage.journal<{ x: number }>('demo/moves', { json: true });
    moves.append({ x: 1 }, { x: 2 });
    fs.appendFileSync('/var/lib/demo/moves.log', '{"x":');
    eq(moves.read().map((m) => m.x).join(','), '1,2', 'a line cut short by a restart is left out');
    eq(moves.limit, null);
    throws(() => storage.journal('x', { limit: -1 }), 'ERR_OUT_OF_RANGE');
}

// ── storage/promises ────────────────────────────────────────────────────────────────────────────────────────────────

{
    let state = storagePromises.open<{ n: number }>('async/state');
    eq(await state.get(), undefined);
    await state.set({ n: 1 });
    eq((await state.get())!.n, 1);
    eq(storage.open<{ n: number }>('async/state').get()!.n, 1, 'the same file as storage');
    eq((await state.update(async (old) => ({ n: old!.n + 1 })))!.n, 2, 'fn may return a promise');
    await state.delete();
    eq(await state.get(), undefined);
    throws(() => storagePromises.open(''), 'ERR_INVALID_ARG_VALUE', 'open() itself checks the name');
    await rejects(state.update(1 as never), 'ERR_INVALID_ARG_TYPE');

    let counter = storagePromises.open<number>('async/counter');
    await Promise.all(Array.from({ length: 10 }, () => counter.update((n) => (n ?? 0) + 1)));
    eq(await counter.get(), 10, 'promise updates of one process wait for each other');

    eq(await storagePromises.lock('async/counter', async () => {
        await prelude.sleep(1);
        throws(() => storage.open<number>('async/counter').update((n) => n! + 1), 'ERR_STORAGE_LOCKED',
            'a blocking update cannot wait for the process\'s own promise work');
        await rejects(counter.update((n) => n! + 1, { timeout: 100 }), 'ERR_STORAGE_LOCKED',
            'promise work inside lock() waits for the lock itself');
        return 'ok';
    }), 'ok');
    eq(await counter.get(), 10);

    let log = storagePromises.journal('async/log', { limit: 2 });
    await log.append('a', 'b', 'c');
    eq((await log.read()).join(','), 'b,c');
    await log.rewrite(['z']);
    eq((await log.read()).join(','), 'z');
    await log.clear();
    eq((await log.read()).length, 0);
}

// ── two processes ───────────────────────────────────────────────────────────────────────────────────────────────────

{
    fs.writeFileSync('/racer.js', `
        const storage = require('storage');
        const counter = storage.open('race/counter');
        const log = storage.journal('race/log');
        for (let i = 0; i < 20; i++) {
            counter.update((n) => (n === undefined ? 0 : n) + 1);
            log.append('child ' + i);
        }
    `);
    let child = spawn('/racer.js', [], { stdio: 'inherit' });
    let counter = storagePromises.open<number>('race/counter');
    let log = storagePromises.journal('race/log');
    for (let i = 0; i < 20; i++) {
        await counter.update((n) => (n ?? 0) + 1);
        await log.append('parent ' + i);
    }
    eq(await exited(child), 0, 'the child ran');
    eq(await counter.get(), 40, 'no update lost');
    let entries = await log.read();
    eq(entries.length, 40, 'no entry lost');
    eq(entries.filter((e) => e.startsWith('child ')).length, 20);
    eq(fs.existsSync('/var/lib/race/.counter.json.lock'), false);
}

console.log('storage ok');
