-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

require("internal/events").on("alarm", function(id)
    reply(id)
    process.exit(0)
end)
keepAlive()
print("listening")
