// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/fs.ts — `fs`: Node's file system module for the computer's drives, around the native `internal/fs` (#62).
// Every operation comes as `fooSync` (blocking, throws) and `foo` (callback); `fs/promises` has the promise flavour.
// The CC extensions (`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`) are here too.

import native from 'internal/fs';

export const access = native.access;
export const accessSync = native.accessSync;
export const appendFile = native.appendFile;
export const appendFileSync = native.appendFileSync;
export const copyFile = native.copyFile;
export const copyFileSync = native.copyFileSync;
export const cp = native.cp;
export const cpSync = native.cpSync;
export const exists = native.exists;
export const existsSync = native.existsSync;
export const getCapacity = native.getCapacity;
export const getDrive = native.getDrive;
export const getFreeSpace = native.getFreeSpace;
export const isReadOnly = native.isReadOnly;
export const lstat = native.lstat;
export const lstatSync = native.lstatSync;
export const mkdir = native.mkdir;
export const mkdirSync = native.mkdirSync;
export const readdir = native.readdir;
export const readdirSync = native.readdirSync;
export const readFile = native.readFile;
export const readFileSync = native.readFileSync;
export const realpath = native.realpath;
export const realpathSync = native.realpathSync;
export const rename = native.rename;
export const renameSync = native.renameSync;
export const rm = native.rm;
export const rmdir = native.rmdir;
export const rmdirSync = native.rmdirSync;
export const rmSync = native.rmSync;
export const stat = native.stat;
export const statSync = native.statSync;
export const unlink = native.unlink;
export const unlinkSync = native.unlinkSync;
export const writeFile = native.writeFile;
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
