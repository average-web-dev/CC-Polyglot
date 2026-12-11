-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `timers`: the timer globals as a module (timers.ts in Lua; the same functions), and `timers.async`, the forms that
--- wait in a task (JS's `timers.promises`).

local timers = {
    setTimeout = setTimeout,
    clearTimeout = clearTimeout,
    setInterval = setInterval,
    clearInterval = clearInterval,
    setImmediate = setImmediate,
    clearImmediate = clearImmediate,
}

timers.async = require("timers/async")

return timers
