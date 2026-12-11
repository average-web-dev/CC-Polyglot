-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

require("internal/events").on("alarm", function(id)
    print("start " .. id)
    delay(tostring(id))
    print("end " .. id)
    if id == 2 then process.exit(0) end
end)
keepAlive()
print("listening")
