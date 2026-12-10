// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `path` — Node's path module, POSIX flavour (ROM module /rom/lang/js/lib/path).

interface PathParts {
    /** `/` for an absolute path, `''` otherwise. */
    root: string;
    dir: string;
    /** The last segment (`name` + `ext`). */
    base: string;
    ext: string;
    name: string;
}

interface PathModule {
    /** The segment separator, `/`. */
    readonly sep: '/';
    /** The separator of PATH-like lists, `:`. */
    readonly delimiter: ':';
    /** This module (CC paths are POSIX paths). */
    readonly posix: PathModule;
    /** Resolve `.` and `..` and repeated separators. */
    normalize(path: string): string;
    isAbsolute(path: string): boolean;
    /** Join the segments with `/` and normalize the result. */
    join(...paths: string[]): string;
    /** An absolute path: the segments from right to left until one is absolute, else against `process.cwd()`. */
    resolve(...paths: string[]): string;
    /** The relative path from `from` to `to`. */
    relative(from: string, to: string): string;
    /** The parent directory. */
    dirname(path: string): string;
    /** The last segment, without `suffix` if it ends with it. */
    basename(path: string, suffix?: string): string;
    /** The extension of the last segment, from its last `.` (`''` if none, or for dot files). */
    extname(path: string): string;
    parse(path: string): PathParts;
    format(parts: Partial<PathParts>): string;
    toNamespacedPath(path: string): string;
}

declare function require(id: "path"): PathModule;
declare function require(id: "node:path"): PathModule;
declare module "path" { const path: PathModule; export = path; }
declare module "node:path" { const path: PathModule; export = path; }
