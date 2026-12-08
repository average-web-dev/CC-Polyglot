// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/path.ts — Node's `path` module (POSIX flavour: CC paths are `/`-separated).
//
//   path.join('/rom', 'bin', '../lib')      '/rom/lib'
//   path.resolve('notes.txt')               against process.cwd()
//   path.basename('/a/b.txt', '.txt')       'b'
//   path.parse('/a/b.txt')                  { root: '/', dir: '/a', base: 'b.txt', ext: '.txt', name: 'b' }

import proc from 'process';
import { validateObject, validateString } from '/rom/lib/internal/validators';
// The module itself, as `posix` (its exports object on Rhino, its namespace on GraalJS).
import posix from 'path';

export const sep = '/';
/** The separator of PATH-like lists. */
export const delimiter = ':';

/** Resolve `.` and `..` segments of a path's segments (leading `..` are kept unless the path is absolute). */
function normalizeSegments(path: string, absolute: boolean): string {
    let out: string[] = [];
    for (let segment of path.split('/')) {
        if (segment === '' || segment === '.') continue;
        if (segment === '..') {
            if (out.length > 0 && out[out.length - 1] !== '..') out.pop();
            else if (!absolute) out.push('..');
        } else {
            out.push(segment);
        }
    }
    return out.join('/');
}

export function normalize(path: string): string {
    validateString(path, 'path');
    if (path.length === 0) return '.';
    let absolute = path.startsWith('/');
    let trailing = path.endsWith('/');
    let result = normalizeSegments(path, absolute);
    if (result.length === 0) return absolute ? '/' : trailing ? './' : '.';
    if (trailing) result += '/';
    return absolute ? '/' + result : result;
}

export function isAbsolute(path: string): boolean {
    validateString(path, 'path');
    return path.startsWith('/');
}

export function join(...paths: string[]): string {
    for (let path of paths) validateString(path, 'path');
    let joined = paths.filter((path) => path.length > 0).join('/');
    return joined.length === 0 ? '.' : normalize(joined);
}

/** An absolute path: the segments from right to left until one is absolute, else against process.cwd(). */
export function resolve(...paths: string[]): string {
    let resolved = '';
    let absolute = false;
    for (let i = paths.length - 1; i >= -1 && !absolute; i--) {
        let path = i >= 0 ? paths[i] : proc.cwd();
        validateString(path, `paths[${i}]`);
        if (path.length === 0) continue;
        resolved = resolved.length === 0 ? path : `${path}/${resolved}`;
        absolute = path.startsWith('/');
    }
    return '/' + normalizeSegments(resolved, true);
}

/** The relative path from `from` to `to` (both resolved first). */
export function relative(from: string, to: string): string {
    validateString(from, 'from');
    validateString(to, 'to');
    let fromParts = resolve(from).split('/').filter((s) => s.length > 0);
    let toParts = resolve(to).split('/').filter((s) => s.length > 0);
    let common = 0;
    while (common < fromParts.length && common < toParts.length && fromParts[common] === toParts[common]) common++;
    let up = fromParts.slice(common).map(() => '..');
    return [...up, ...toParts.slice(common)].join('/');
}

export function dirname(path: string): string {
    validateString(path, 'path');
    if (path.length === 0) return '.';
    let end = path.length;
    while (end > 1 && path[end - 1] === '/') end--;
    let slash = path.lastIndexOf('/', end - 1);
    if (slash < 0) return '.';
    if (slash === 0) return '/';
    let dir = path.slice(0, slash);
    while (dir.length > 1 && dir.endsWith('/')) dir = dir.slice(0, -1);
    return dir;
}

export function basename(path: string, suffix?: string): string {
    validateString(path, 'path');
    if (suffix !== undefined) validateString(suffix, 'suffix');
    let end = path.length;
    while (end > 0 && path[end - 1] === '/') end--;
    let base = path.slice(path.lastIndexOf('/', end - 1) + 1, end);
    if (suffix !== undefined && suffix !== base && base.endsWith(suffix)) base = base.slice(0, base.length - suffix.length);
    return base;
}

export function extname(path: string): string {
    validateString(path, 'path');
    let base = basename(path);
    let dot = base.lastIndexOf('.');
    return dot <= 0 ? '' : base.slice(dot);
}

export interface ParsedPath {
    root: string;
    dir: string;
    base: string;
    ext: string;
    name: string;
}

export function parse(path: string): ParsedPath {
    validateString(path, 'path');
    let root = path.startsWith('/') ? '/' : '';
    let base = basename(path);
    let ext = extname(path);
    let dir = path.length === 0 ? '' : dirname(path);
    if (dir === '.' && !path.startsWith('.')) dir = '';
    return { root, dir, base, ext, name: ext.length > 0 ? base.slice(0, base.length - ext.length) : base };
}

export function format(parts: Partial<ParsedPath>): string {
    validateObject(parts, 'pathObject');
    let dir = parts.dir || parts.root || '';
    let ext = parts.ext || '';
    if (ext.length > 0 && !ext.startsWith('.')) ext = '.' + ext;
    let base = parts.base || (parts.name || '') + ext;
    if (dir.length === 0) return base;
    return dir === parts.root ? dir + base : `${dir}/${base}`;
}

/** Node's Windows helper; on POSIX the path unchanged. */
export function toNamespacedPath(path: string): string {
    return path;
}

/** The POSIX flavour: this module itself. */
export { posix };

// The exports implement the module's public type (types/path.d.ts).
type Exports<T extends PathModule> = T;
type _Exports = Exports<typeof import('/rom/lib/path')>;
