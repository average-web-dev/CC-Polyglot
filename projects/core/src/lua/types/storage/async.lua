-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta storage/async

---`storage` in a task (JS's `storage/promises`): waiting for a lock lets the process's other tasks run. Task work of
---the same process waits for the lock too, so a `lock` function must not `update` the same value.
---@class StorageAsyncModule
---@field DIR string Where relative names go (`/var/lib`).
local storage = {}

---The value `name`, as `storage.open`; its `update` and the lock wait in the task.
---@param name string
---@param options? StoreOptions
---@return StoredValue
function storage.open(name, options) end

---The journal `name`, as `storage.journal`; its writes wait for the lock in the task.
---@param name string
---@param options? JournalOptions
---@return StoredJournal
function storage.journal(name, options) end

---Run `fn` holding the lock of `name`, waiting for it in the task; `fn` may wait in the task too.
---@generic R
---@param name string
---@param fn fun(): R
---@param options? LockOptions
---@return R
---@return StorageError|nil err
function storage.lock(name, fn, options) end

return storage
