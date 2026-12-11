-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

setTimeout(function()
    print("tick")
    process.exitCode = 4
end, 50)
