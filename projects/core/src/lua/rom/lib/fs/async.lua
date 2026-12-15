-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `fs/async`: `fs` in a task (JS's `fs/promises`): the same functions with the same results, each waiting in the
--- calling task while the process's other tasks go on.

local core = require("internal/fs_core")

return core.new(core.tasks)
