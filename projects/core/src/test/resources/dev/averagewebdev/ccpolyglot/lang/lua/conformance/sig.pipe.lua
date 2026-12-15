-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

print("ready")
receive()
require("timer").every(10, function() print("more") end)
