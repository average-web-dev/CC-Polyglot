-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `screen`: the computer's screen as virtual consoles (screen.ts in Lua), around the native `internal/screen`.
--- Consoles count from 1 in Lua.

local native = require("internal/screen")

local screen = {}
for _, name in ipairs({
    "activate", "getConsole", "getConsoleCount", "getConsoles", "getVisible", "isActive", "isColor", "show",
}) do
    screen[name] = native[name]
end

return screen
