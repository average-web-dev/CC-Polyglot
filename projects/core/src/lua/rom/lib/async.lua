-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- Tasks and waiting without promises (20.L, Q23), after Neovim's vim.async: every entry point of a program (its
--- main chunk, a listener, a timer callback) runs as a task, so `await` works everywhere.
---
--- ```lua
--- local async = require("async")
--- local a = async.run(function() async.sleep(100) return "a" end)
--- local b = async.run(function() return "b" end)
--- print(async.await(a), async.await(b))
--- ```
local tasks = require("internal/async")

return {
    run = tasks.run,
    await = tasks.await,
    pawait = tasks.pawait,
    wrap = tasks.wrap,
    sleep = tasks.sleep,
    timeout = tasks.timeout,
    iter = tasks.iter,
    semaphore = tasks.semaphore,
    checkpoint = tasks.checkpoint,
    isClosing = tasks.isClosing,
}
