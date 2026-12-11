---
module: storage
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# storage

<!-- seed -->
Program state that survives restarts: `import storage from 'storage'` (or `storage/promises`, the same with
promises).

A relative name is a file under `/var/lib` (`.json` for values, `.log` for journals); an absolute path is used as it
is. Values are JSON (`{ indent: 2 }` for a file people edit by hand).

### Crash safety

`set` writes the new JSON to `.<file>.tmp` next to the file and renames it over the file. A restart at any moment
leaves the old or the new value: `get` falls back to the replacement when the file is missing or damaged. A damaged
file with nothing to fall back to throws `ERR_STORAGE_INVALID` rather than being replaced silently.

A journal appends one line per entry (text, or JSON with `{ json: true }`; a line cut short by a restart is left out).
With a `limit`, `read` returns the newest entries and an append cuts the file back once it is 25 % over the limit.

### Two processes

`update`, `storage.lock(name, fn)` and the journal's writes take a lock: a file `.<file>.lock` naming the holding
process. A lock whose process has ended (also across a reboot) is free; otherwise callers wait (`{ timeout }`, default
10 s) and then fail with `ERR_STORAGE_LOCKED`. `set` takes no lock: of two processes writing, the last one wins. In
`storage/promises`, a `lock` callback must not `update` the same value: it would wait for itself.

## DIR {#DIR}

<!-- seed -->
Where relative names go (`/var/lib`).

## StorageError {#StorageError}

<!-- seed -->


## StorageError.code {#StorageError.code}

<!-- seed -->


## StorageError.path {#StorageError.path}

<!-- seed -->
The file concerned.

## open {#open}

<!-- seed -->
The value `name`: a relative name is a file under /var/lib (`stripmine/state` → `/var/lib/stripmine/state.json`),
an absolute path is used as it is. Nothing is read until `get()`.

## journal {#journal}

<!-- seed -->
The journal `name`: a relative name is `/var/lib/<name>.log`, an absolute path is used as it is.

## lock {#lock}

<!-- seed -->
Run `fn` holding the lock of `name` (named like `open`; pass a journal's `path` for a journal), and return its
result. The lock is a file `.<base>.lock` next to the value naming the holding process; one whose process has
ended counts as free. A process that holds the lock may take it again (`update()` inside `fn`).
