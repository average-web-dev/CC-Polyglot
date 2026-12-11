-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

local message = receive()
-- A handle's method with ":" (Q27 of 20.L); "." works too (block.stdin).
message.pipe:write("through the handle\n")
-- A pipe's `end` is `close` in Lua, where `end` is a keyword.
message.pipe:close()
