-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local stdin = kernel.stdio().stdin.pipe
while true do
    local text = stdin.read()
    if text == nil then break end
    io.write(text)
end
