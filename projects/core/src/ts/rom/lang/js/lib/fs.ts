// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/fs.ts — `fs`: Node's file system module for the computer's drives, around the native `internal/fs` (#62).
// Every operation comes as `fooSync` (blocking, throws; the native `foo`) and `foo` (callback, on the promise form);
// `fs/promises` has the promise flavour.
// The CC extensions (`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`) are here too.

import native from 'internal/fs';
import promised from 'internal/fs/promises';
import { validateFunction } from '/rom/lang/js/lib/internal/validators';

/**
 * Node's callback form `name` on the promise form: `callback(err)` or `callback(null, value)`; `exists` calls
 * `callback(boolean)`.
 */
function callbackForm<K extends FsOperation>(_name: K, promise: (...args: any[]) => Promise<unknown>,
                                             existsStyle = false): FsModule[K] {
    return ((...args: unknown[]) => {
        let callback = args.pop();
        validateFunction(callback, 'cb');
        let done = callback as (...results: unknown[]) => void;
        promise(...args).then(
            (value) => existsStyle ? done(value) : value === undefined ? done(null) : done(null, value),
            (error: unknown) => existsStyle ? done(false) : done(error));
    }) as unknown as FsModule[K];
}

export const access = callbackForm('access', promised.access);
export const accessSync = native.access;
export const appendFile = callbackForm('appendFile', promised.appendFile);
export const appendFileSync = native.appendFile;
export const copyFile = callbackForm('copyFile', promised.copyFile);
export const copyFileSync = native.copyFile;
export const cp = callbackForm('cp', promised.cp);
export const cpSync = native.cp;
export const exists = callbackForm('exists', promised.exists, true);
export const existsSync = native.exists;
export const getCapacity = native.getCapacity;
export const getDrive = native.getDrive;
export const getFreeSpace = native.getFreeSpace;
export const isReadOnly = native.isReadOnly;
export const lstat = callbackForm('lstat', promised.lstat);
export const lstatSync = native.lstat;
export const mkdir = callbackForm('mkdir', promised.mkdir);
export const mkdirSync = native.mkdir;
export const readdir = callbackForm('readdir', promised.readdir);
export const readdirSync = native.readdir;
export const readFile = callbackForm('readFile', promised.readFile);
export const readFileSync = native.readFile;
export const realpath = callbackForm('realpath', promised.realpath);
export const realpathSync = native.realpath;
export const rename = callbackForm('rename', promised.rename);
export const renameSync = native.rename;
export const rm = callbackForm('rm', promised.rm);
export const rmdir = callbackForm('rmdir', promised.rmdir);
export const rmdirSync = native.rmdir;
export const rmSync = native.rm;
export const stat = callbackForm('stat', promised.stat);
export const statSync = native.stat;
export const unlink = callbackForm('unlink', promised.unlink);
export const unlinkSync = native.unlink;
export const writeFile = callbackForm('writeFile', promised.writeFile);
export const writeFileSync = native.writeFile;

/** Access modes and copy flags (`fs.constants.F_OK`, `fs.constants.COPYFILE_EXCL`, …). */
export const constants = native.constants;
export const F_OK = native.F_OK;
export const R_OK = native.R_OK;
export const W_OK = native.W_OK;
export const X_OK = native.X_OK;

// The exports implement the module's public type (types/fs.d.ts).
type Exports<T extends FsModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/fs')>;
