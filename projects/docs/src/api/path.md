---
module: path
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# path

Working with paths as text: joining, resolving, splitting and comparing them, without touching the file system. A
computer's paths are POSIX paths (`/` between the segments, an absolute path starts with `/`); the module follows
Node.js's POSIX `path`.

Lua's `path` has Penlight's names (`pl.path`): `normpath`, `isabs`, `join`, `abspath`, `relpath`, `dirname`,
`basename`, `extension`, `splitext` and `splitpath`, and `dirsep` for `delimiter`. As in Penlight, `join` starts again
at an absolute part.

## sep {#sep}

The separator between the segments of a path: `/`.

## delimiter {#delimiter}

The separator between the paths of a list such as `PATH`: `:`.

## posix {#posix}

The module itself: its POSIX functions are the only ones a computer needs.

## normalize {#normalize}

A path in its shortest form: `.` segments removed, `..` segments applied, repeated separators made one. A trailing
separator is kept; an empty path becomes `.`.

## isAbsolute {#isAbsolute}

Whether a path is absolute, that is, starts with `/`.

## join {#join}

Joins the given segments with `/` and normalizes the result. Empty segments are skipped; nothing left gives `.`.

## resolve {#resolve}

An absolute path from the given segments, read from right to left until one is absolute; if none is, the program's
working directory comes first. The result is normalized and has no trailing separator.

## relative {#relative}

The path that leads from one path to another (both resolved first): `..` for each segment to leave, then the
segments to enter. Empty when they are the same.

## dirname {#dirname}

The directory part of a path: everything before its last segment (`/` for a segment at the root, `.` for a path
without a directory).

## basename {#basename}

The last segment of a path, without a trailing separator. Given a suffix the segment ends with, without that suffix.

## extname {#extname}

The extension of a path's last segment: from its last `.` to its end. Empty when there is none, and for a name that
only starts with a dot (`.profile`).

## parse {#parse}

Splits a path into its parts: the root (`/` or nothing), the directory, the base (the last segment), its name and
its extension.

## format {#format}

Builds a path from the parts `parse` gives: the directory (or the root) and the base (or the name and the
extension).

## toNamespacedPath {#toNamespacedPath}

The path unchanged: namespaced paths exist only on Windows.

## dirsep {#dirsep}

In Lua (Penlight's name for `delimiter`): the separator between the paths of a list such as `PATH`, `:`.

## normpath {#normpath}

In Lua (`normalize`): the path with `.` and `..` resolved and repeated slashes merged.

## isabs {#isabs}

In Lua (`isAbsolute`): whether the path starts with `/`.

## abspath {#abspath}

In Lua (`resolve` for one path): the absolute form of a path, against a directory (the working directory if none).

## relpath {#relpath}

In Lua (`relative`, the arguments the other way round): a path relative to a start directory (the working directory
if none).

## extension {#extension}

In Lua (`extname`): the extension of the last segment, with its dot, or nothing.

## splitext {#splitext}

In Lua: the path without its extension, and the extension, as two results.

## splitpath {#splitpath}

In Lua (`parse`'s `dir` and `base`): the directory part and the last segment, as two results.

## PathParts {#PathParts}

The parts of a path, as `parse` gives them and `format` takes them.

- `root` (string): `/` for an absolute path, empty otherwise.
- `dir` (string): the directory the last segment is in.
- `base` (string): the last segment: `name` and `ext` together.
- `ext` (string): the extension of the last segment, with its dot; empty when there is none.
- `name` (string): the last segment without its extension.
