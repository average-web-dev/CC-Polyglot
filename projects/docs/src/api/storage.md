---
module: storage
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# storage

A program's state that survives restarts: values that are replaced as a whole, journals that grow line by line, and
locks for work two processes must not do at once. The module comes in a blocking and a promise flavour
(`storage/promises`; in Lua `storage/async`, which waits in the task). Both languages keep the same files.

A relative name is a file under `/var/lib` (`.json` for a value, `.log` for a journal); an absolute path is used as it
is. Values are stored as JSON, indented on request for a file people edit by hand.

### Safe against restarts
Storing a value writes the new JSON to a temporary file next to the file and renames it over the file, so a restart
at any moment leaves the old or the new value: reading falls back to the temporary file when the file is missing or
damaged. A damaged file with nothing to fall back to fails with `ERR_STORAGE_INVALID` instead of being replaced
silently.

A journal adds one line per entry (text, or JSON); a line cut short by a restart is left out. With a limit, reading
gives the newest entries, and adding cuts the file back once it is a quarter over the limit.

### Two processes
Updating a value, the journal's writes and `lock` take a lock: a file next to the value that names the process
holding it. A lock whose process has ended (also across a reboot) is free; otherwise callers wait (10 seconds by
default) and then fail with `ERR_STORAGE_LOCKED`. Plainly storing a value takes no lock: of two processes writing, the
last one wins. In the promise flavour, work done under a lock must not update the same value: it would wait for
itself.

## DIR {#DIR}

The directory relative names are stored under: `/var/lib`.

## StorageError {#StorageError}

The error of a storage that cannot be read (`ERR_STORAGE_INVALID`) or whose lock stays taken (`ERR_STORAGE_LOCKED`).
In Lua it is the error table a failed call gives with `nil`:

- `name` (string): `StorageError`.
- `code` (string): what went wrong (see `StorageError.code`), or a file system error's code.
- `message` (string): a message for people.
- `path` (string): the file concerned.
- `traceback` (string): where the error was made, as a stack traceback.

## StorageError.code {#StorageError.code}

What went wrong: `ERR_STORAGE_INVALID` or `ERR_STORAGE_LOCKED`.

## StorageError.path {#StorageError.path}

The file concerned.

## open {#open}

A stored value by name (`stripmine/state` is `/var/lib/stripmine/state.json`). Nothing is read until the value is
asked for. The value can be read (with a default), stored, updated under its lock and removed.

## journal {#journal}

A journal by name (`/var/lib/<name>.log` for a relative name), optionally with a limit of entries: entries can be
added and the newest ones read.

## lock {#lock}

Runs a function while holding the lock of a value (named as for `open`; a journal by its path) and gives its result.
A process that holds the lock may take it again, so the function may update the value.

## StoreOptions {#StoreOptions}

How a stored value is written.

- `indent` (number, optional): indent the JSON by this many spaces, for a file people read or edit by hand; 0 (the
  default) writes it on one line.

## JournalOptions {#JournalOptions}

How a journal keeps its entries.

- `limit` (number, optional): keep only the newest this many entries: reading gives at most that many, and once the
  file holds a quarter more, an append cuts it back (at once, as a whole). No limit if not given.
- `json` (boolean, optional): the entries are JSON values, one per line, instead of lines of text.

## LockOptions {#LockOptions}

How long taking a lock waits.

- `timeout` (number, optional): how long to wait for the lock, in milliseconds, before failing with
  `ERR_STORAGE_LOCKED`; 10 000 if not given, 0 tries once.

## StoredValue {#StoredValue}

One value kept in a file, as `open` gives it.

## StoredValue.path {#StoredValue.path}

The file.

## StoredValue.get {#StoredValue.get}

The value; nothing when there is none. If a restart left a complete new value that was not yet put in place, that one is
taken. A damaged file with nothing to fall back to fails with `ERR_STORAGE_INVALID`.

## StoredValue.set {#StoredValue.set}

Replaces the value. The new value is written next to the file and then put in its place at once, so a restart at any
moment leaves the old or the new value. It takes no lock: of two programs writing, the last one wins.

## StoredValue.update {#StoredValue.update}

Reads, changes and writes the value while holding its lock, so two programs updating it at once lose neither change. The
given function gets the current value (nothing when there is none) and gives the new one; nothing deletes it. Gives the
new value.

## StoredValue.delete {#StoredValue.delete}

Deletes the value, and a new value a restart may have left.

## StoredJournal {#StoredJournal}

A log kept in a file that entries are only added to, one per line, oldest first, as `journal` gives it.

## StoredJournal.path {#StoredJournal.path}

The file.

## StoredJournal.limit {#StoredJournal.limit}

The most entries it keeps; nothing for no limit.

## StoredJournal.append {#StoredJournal.append}

Adds entries at the end while holding the lock (a text entry must be one line); once the file holds a quarter more than
the limit, it is cut back.

## StoredJournal.read {#StoredJournal.read}

The newest entries, up to the limit, oldest first.

## StoredJournal.rewrite {#StoredJournal.rewrite}

Replaces every entry at once, while holding the lock.

## StoredJournal.clear {#StoredJournal.clear}

Deletes every entry.
