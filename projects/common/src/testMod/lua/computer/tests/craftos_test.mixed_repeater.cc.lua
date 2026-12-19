-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Computer 26, CraftOS on a wired network of its own (20.7): CC's rednet reaches the JS host "bravo" (computer 28, on
-- the other network) only through the JS repeater (computer 27, the service rednet-repeat): lookup, a message and its
-- echo, a broadcast. Then CC's own `chat host ccroom`, which the JS computer joins with our chat messages; it says
-- "chat-done" when it has logged out.

local file = assert(io.open("/client.lua", "w"))
file:write([[
rednet.open(peripheral.getName(peripheral.find("modem")))

local id
for _ = 1, 60 do
    id = rednet.lookup("echo", "bravo")
    if id then break end
end
assert(id == 28, "lookup: " .. tostring(id))

rednet.send(id, { 1, 2, n = 2 }, "echo")
local from, reply = rednet.receive("echo-reply", 10)
assert(from == id, "no reply")
assert(reply[1] == 1 and reply[2] == 2 and reply.n == 2, "the reply " .. textutils.serialise(reply))

rednet.broadcast("to all", "echo")
from, reply = rednet.receive("echo-reply", 10)
assert(from == id and reply == "to all", "the broadcast's reply " .. tostring(reply))

parallel.waitForAny(function()
    -- `craftos -s` runs no startup, so /rom/programs/rednet is not on the path.
    local ran = shell.run("/rom/programs/rednet/chat.lua", "host", "ccroom")
    error("the chat host ended: " .. tostring(ran))
end, function()
    local from, result = rednet.receive("chat-done", 60)
    assert(from == id and result == "ok", "the JS chat client: " .. tostring(result))
end)
print("done")
]])
file:close()

local pipe = assert(io.popen("craftos -s /client.lua 2>&1"))
local output = pipe:read("a")
local _, how, code = pipe:close()
if how ~= "exit" or code ~= 0 or not output:find("done", 1, true) then
    error("CraftOS: " .. tostring(how) .. " " .. tostring(code) .. "\n" .. output)
end
