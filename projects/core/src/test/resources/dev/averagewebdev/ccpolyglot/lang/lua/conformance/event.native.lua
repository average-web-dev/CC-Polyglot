-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

print("listening")
local _, id = os.pullEvent("alarm")
reply(id)
