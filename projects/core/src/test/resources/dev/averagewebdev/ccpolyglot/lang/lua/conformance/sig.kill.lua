-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

process.on("SIGTERM", function() print("handler") end)
process.on("exit", function() print("cleanup") end)
print("ready")
local ok, err = pcall(kernel.receive)
print("cleanup")
if not ok then error(err, 0) end
