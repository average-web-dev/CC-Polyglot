-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `storage/async`: `storage` in a task (JS's `storage/promises`): waiting for a lock lets the process's other tasks
--- run. Task work of the same process waits for the lock too, so a `lock` function must not `update` the same value.

local core = require("internal/storage_core")

return core.module(core.tasks)
