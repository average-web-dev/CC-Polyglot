-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `timer`: Lua's timers (20.L L7, after luv's timers and hump.timer; JS's are the timer globals). A Timer handle
--- runs its function later and can be cancelled, reset and unref'd; `timer/async` (`timer.async`) waits in a task.
---
--- ```lua
--- local t = timer.after(500, print, "half a second later")
--- local tick = timer.every(1000, function() print("tick") end)
--- tick:cancel()
--- timer.immediate(print, "on the next turn of the loop")
--- ```

local native = require("internal/timer")

return {
    Timer = native.Timer,
    after = native.after,
    every = native.every,
    immediate = native.immediate,
    async = require("timer/async"),
}
