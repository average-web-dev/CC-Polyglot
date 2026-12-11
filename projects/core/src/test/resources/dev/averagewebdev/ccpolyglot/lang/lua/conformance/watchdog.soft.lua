-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

print("ready")
-- A debug hook that never returns does not hold the watchdog off either.
debug.sethook(function() pcall(function() while true do end end) end, "", 1)
while true do end
