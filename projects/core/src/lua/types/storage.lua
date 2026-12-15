-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta storage

---Program state that survives restarts: JSON values replaced atomically, append-only journals with a size limit, and
---the lock both take. The files are the same as JavaScript's. `storage/async` waits for a lock in the task.
---@class StorageModule
---@field DIR string Where relative names go (`/var/lib`).
local storage = {}

---A failure of `storage`: a damaged value with nothing to fall back to, or a lock not released in time. The
---operations give nil and the error for it (and for a file system error such as `ENOSPC`); a misuse (a bad argument,
---a value JSON cannot hold) raises, and so does an error of the caller's own `fn`.
---@class StorageError
---@field name string "StorageError".
---@field code "ERR_STORAGE_INVALID"|"ERR_STORAGE_LOCKED"
---@field message string
---@field path string The file concerned.
---@field traceback string Where it was raised.

---@class StoreOptions
---@field indent? integer Indent the JSON by this many spaces (at most 10); 0 (default) writes it on one line.

---@class LockOptions
---@field timeout? integer How long to wait for the lock, in milliseconds (default 10 000; 0: try once), before failing with `ERR_STORAGE_LOCKED`.

---@class JournalOptions
---@field limit? integer Keep only the newest `limit` entries; once the file holds 25 % more an append cuts it back. Default: no limit.
---@field json? boolean Entries are JSON values, one per line, instead of lines of text.

---One value kept in a file (`storage.open`). Values are JSON values as the `json` module maps them.
---@class StoredValue
---@field path string The file.
local StoredValue = {}

---The value, or nil when there is none. Falls back to a complete replacement that a restart left before it was
---renamed; a damaged file with nothing to fall back to gives nil and an `ERR_STORAGE_INVALID` error.
---@return any
---@return StorageError|table|nil err
function StoredValue:get() end

---Replace the value: the new JSON is written next to the file and renamed over it, so a restart at any moment leaves
---the old or the new value. Takes no lock: of two processes writing, the last one wins.
---@param value any
---@return true|nil
---@return table|nil err
function StoredValue:set(value) end

---Read, change and write the value under the lock (`storage.lock`). `fn` gets the current value (nil: none) and
---returns the new one; nil deletes it. Returns the new value, or nil and the error (`ERR_STORAGE_LOCKED` when the
---lock is not released in time).
---@param fn fun(value: any): any
---@param options? LockOptions
---@return any
---@return StorageError|table|nil err
function StoredValue:update(fn, options) end

---Delete the value (and a replacement left by a restart).
---@return true|nil
---@return table|nil err
function StoredValue:delete() end

---An append-only log kept in a file, one entry per line, oldest first (`storage.journal`).
---@class StoredJournal
---@field path string The file.
---@field limit integer|nil The most entries it keeps, or nil.
local StoredJournal = {}

---Append entries (a text entry must be one line), under the lock; cuts the file back once it is 25 % over the limit.
---@param ... any
---@return true|nil
---@return StorageError|table|nil err
function StoredJournal:append(...) end

---The newest `limit` entries, oldest first.
---@return any[]|nil
---@return table|nil err
function StoredJournal:read() end

---Replace every entry (atomically, under the lock).
---@param entries any[]
---@return true|nil
---@return StorageError|table|nil err
function StoredJournal:rewrite(entries) end

---Delete every entry.
---@return true|nil
---@return StorageError|table|nil err
function StoredJournal:clear() end

---The value `name`: a relative name is a file under /var/lib (`stripmine/state` → `/var/lib/stripmine/state.json`),
---an absolute path is used as it is. Nothing is read until `get()`.
---@param name string
---@param options? StoreOptions
---@return StoredValue
function storage.open(name, options) end

---The journal `name`: a relative name is `/var/lib/<name>.log`, an absolute path is used as it is.
---@param name string
---@param options? JournalOptions
---@return StoredJournal
function storage.journal(name, options) end

---Run `fn` holding the lock of `name` (named like `open`; pass a journal's `path` for a journal), and return what it
---returns, or nil and an `ERR_STORAGE_LOCKED` error when the lock is not released in time (`fn` does not run then).
---A process that holds the lock may take it again (`update` inside `fn`).
---@generic R
---@param name string
---@param fn fun(): R
---@param options? LockOptions
---@return R
---@return StorageError|nil err
function storage.lock(name, fn, options) end

return storage
