-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

kernel.catchSignal(os.getpid(), "SIGTERM", true)
print("ready")
repeat local _, name = os.pullEvent("signal") until name == "SIGTERM"
print("caught")
os.exit(5)
