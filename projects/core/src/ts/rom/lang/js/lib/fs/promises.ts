// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/fs/promises.ts — `fs/promises`: every `fs` operation returning a promise (Node's `fs/promises`), around the
// native `internal/fs/promises`.

import native from 'internal/fs/promises';

export const access = native.access;
export const appendFile = native.appendFile;
export const copyFile = native.copyFile;
export const cp = native.cp;
export const exists = native.exists;
export const getCapacity = native.getCapacity;
export const getDrive = native.getDrive;
export const getFreeSpace = native.getFreeSpace;
export const isReadOnly = native.isReadOnly;
export const lstat = native.lstat;
export const mkdir = native.mkdir;
export const readdir = native.readdir;
export const readFile = native.readFile;
export const realpath = native.realpath;
export const rename = native.rename;
export const rm = native.rm;
export const rmdir = native.rmdir;
export const stat = native.stat;
export const unlink = native.unlink;
export const writeFile = native.writeFile;

export const constants = native.constants;

// The exports implement the module's public type (types/fs.d.ts).
type Exports<T extends FsModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/fs/promises')>;
