-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

if args[1] == "child" then
    receive()
else
    local program = arg[0]
    local max = tonumber(args[1])
    local started = 0
    local ok, e = pcall(function()
        for _ = 0, max do
            local info = kernel.spawn({ argv = { "conformance", program, "child" }, cwd = "/" })
            kernel.start(info.pid, { program = program, stdin = "ignore", stdout = "ignore", stderr = "ignore" })
            started = started + 1
        end
    end)
    if ok then fail("no limit after " .. started) end
    reply({ code = type(e) == "table" and e.code or tostring(e), started = started })
end
