-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

require("timer").after(50, function()
    print("tick")
    process.exitCode = 4
end)
