-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

process.on("SIGTERM", function()
    print("caught")
    process.exit(5)
end)
keepAlive()
print("ready")
