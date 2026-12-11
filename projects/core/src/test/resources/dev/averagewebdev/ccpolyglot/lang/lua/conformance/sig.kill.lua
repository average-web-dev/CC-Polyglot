-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Lua has no exit hooks or finally: the caught SIGTERM is the only code that could run.
kernel.catchSignal(os.getpid(), "SIGTERM", true)
print("ready")
while true do
    local _, name = os.pullEvent("signal")
    if name == "SIGTERM" then print("handler") end
end
