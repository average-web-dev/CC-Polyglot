-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- A GPS host in CraftOS (20.7): CC's `gps host` at its modem's position (in the structure's coordinates), and the
-- rednet host "alpha" of the protocol "echo", which sends every message back with the protocol "echo-reply".

local file = assert(io.open("/host.lua", "w"))
file:write([[
local x, y, z, echo = ...
rednet.open(peripheral.getName(peripheral.find("modem")))
local function serve()
    if echo ~= "echo" then
        while true do os.pullEvent("never") end
    end
    rednet.host("echo", "alpha")
    while true do
        local id, message = rednet.receive("echo")
        rednet.send(id, message, "echo-reply")
    end
end
parallel.waitForAny(function() shell.run("gps", "host", x, y, z) end, serve)
error("the host ended")
]])
file:close()

local _, how, code = os.execute("craftos -s /host.lua 1 2 1 echo")
error("CraftOS ended: " .. tostring(how) .. " " .. tostring(code))
