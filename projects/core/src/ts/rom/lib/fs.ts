// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/fs.ts — `fs`: Node's file system module for the computer's drives, around the native `internal/fs` (#62).
// Every operation comes as `fooSync` (blocking, throws) and `foo` (callback); `fs/promises` has the promise flavour.
// The CC extensions (`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`) are here too.

import native from 'internal/fs';
import promised from 'internal/fs/promises';
import { GRAAL } from '/rom/lib/internal/engine';
import { validateFunction } from '/rom/lib/internal/validators';

/**
 * The callback form of `name`. Rhino's native module calls the callback itself (deferred onto its event loop); a
 * GraalJS process has no such scheduler, so there it is the promise form with the callback attached (Node's order:
 * `callback(err)` or `callback(null, value)`; `exists` calls `callback(boolean)`).
 */
function callbackForm<K extends keyof typeof native>(name: K, promise: (...args: any[]) => Promise<unknown>,
                                                     existsStyle = false): (typeof native)[K] {
    if (!GRAAL) return native[name];
    return ((...args: unknown[]) => {
        let callback = args.pop();
        validateFunction(callback, 'cb');
        let done = callback as (...results: unknown[]) => void;
        promise(...args).then(
            (value) => existsStyle ? done(value) : value === undefined ? done(null) : done(null, value),
            (error: unknown) => existsStyle ? done(false) : done(error));
    }) as unknown as (typeof native)[K];
}

export const access = callbackForm('access', promised.access);
export const accessSync = native.accessSync;
export const appendFile = callbackForm('appendFile', promised.appendFile);
export const appendFileSync = native.appendFileSync;
export const copyFile = callbackForm('copyFile', promised.copyFile);
export const copyFileSync = native.copyFileSync;
export const cp = callbackForm('cp', promised.cp);
export const cpSync = native.cpSync;
export const exists = callbackForm('exists', promised.exists, true);
export const existsSync = native.existsSync;
export const getCapacity = native.getCapacity;
export const getDrive = native.getDrive;
export const getFreeSpace = native.getFreeSpace;
export const isReadOnly = native.isReadOnly;
export const lstat = callbackForm('lstat', promised.lstat);
export const lstatSync = native.lstatSync;
export const mkdir = callbackForm('mkdir', promised.mkdir);
export const mkdirSync = native.mkdirSync;
export const readdir = callbackForm('readdir', promised.readdir);
export const readdirSync = native.readdirSync;
export const readFile = callbackForm('readFile', promised.readFile);
export const readFileSync = native.readFileSync;
export const realpath = callbackForm('realpath', promised.realpath);
export const realpathSync = native.realpathSync;
export const rename = callbackForm('rename', promised.rename);
export const renameSync = native.renameSync;
export const rm = callbackForm('rm', promised.rm);
export const rmdir = callbackForm('rmdir', promised.rmdir);
export const rmdirSync = native.rmdirSync;
export const rmSync = native.rmSync;
export const stat = callbackForm('stat', promised.stat);
export const statSync = native.statSync;
export const unlink = callbackForm('unlink', promised.unlink);
export const unlinkSync = native.unlinkSync;
export const writeFile = callbackForm('writeFile', promised.writeFile);
export const writeFileSync = native.writeFileSync;

/** Access modes and copy flags (`fs.constants.F_OK`, `fs.constants.COPYFILE_EXCL`, …). */
export const constants = native.constants;
export const F_OK = native.F_OK;
export const R_OK = native.R_OK;
export const W_OK = native.W_OK;
export const X_OK = native.X_OK;

// The exports implement the module's public type (types/fs.d.ts).
type Exports<T extends FsModule> = T;
type _Exports = Exports<typeof import('/rom/lib/fs')>;
