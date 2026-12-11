---
module: path
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# path

<!-- seed -->
Node's POSIX `path` module: `import path from 'path'`.

- `join(...parts)`, `resolve(...parts)` (against the working directory), `normalize(p)`, `relative(from, to)`.
- `dirname(p)`, `basename(p, ext?)`, `extname(p)`, `isAbsolute(p)`.
- `parse(p)` / `format(parts)`: `{ root, dir, base, name, ext }`.
- `sep` is `/`, `delimiter` is `:`.

## sep {#sep}

<!-- seed -->
The segment separator, `/`.

## delimiter {#delimiter}

<!-- seed -->
The separator of PATH-like lists, `:`.

## posix {#posix}

<!-- seed -->
This module (CC paths are POSIX paths).

## normalize {#normalize}

<!-- seed -->
Resolve `.` and `..` and repeated separators.

## isAbsolute {#isAbsolute}

<!-- seed -->


## join {#join}

<!-- seed -->
Join the segments with `/` and normalize the result.

## resolve {#resolve}

<!-- seed -->
An absolute path: the segments from right to left until one is absolute, else against `process.cwd()`.

## relative {#relative}

<!-- seed -->
The relative path from `from` to `to`.

## dirname {#dirname}

<!-- seed -->
The parent directory.

## basename {#basename}

<!-- seed -->
The last segment, without `suffix` if it ends with it.

## extname {#extname}

<!-- seed -->
The extension of the last segment, from its last `.` (`''` if none, or for dot files).

## parse {#parse}

<!-- seed -->


## format {#format}

<!-- seed -->


## toNamespacedPath {#toNamespacedPath}

<!-- seed -->

