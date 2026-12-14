-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `storage`: program state that survives restarts (#95): JSON values replaced atomically, journals with a limit and
--- the lock both take. A lock held by another process is waited for blocking the process; `storage/async` waits in
--- the task.

local core = require("internal/storage_core")

return core.module(core.blocking)
