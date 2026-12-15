-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's gps and rednet in CraftOS over the modem (20.7): gps.locate with the four hosts of craftos_test.network.h1–h4
-- finds this computer's modem (4, 2, 4); rednet finds the host "alpha" (computer 15), which echoes a message sent to
-- it (its number keys stay numbers) and a broadcast.

local file = assert(io.open("/client.lua", "w"))
file:write([[
rednet.open(peripheral.getName(peripheral.find("modem")))

-- The hosts start CraftOS cold: wait for them.
local x, y, z
for _ = 1, 120 do
    x, y, z = gps.locate(1)
    if x then break end
end
assert(x, "no position")
assert(x == 4 and y == 2 and z == 4, "the position " .. x .. " " .. y .. " " .. z)

local id
for _ = 1, 60 do
    id = rednet.lookup("echo", "alpha")
    if id then break end
end
assert(id == 15, "lookup: " .. tostring(id))
assert(select("#", rednet.lookup("echo")) == 1, "one host of echo")

rednet.send(id, { 1, 2, n = 2, [5] = "x", name = "keys" }, "echo")
local from, reply = rednet.receive("echo-reply", 10)
assert(from == id, "no reply")
assert(reply[1] == 1 and reply[2] == 2 and reply.n == 2 and reply[5] == "x" and reply["1"] == nil and reply.name == "keys",
    "the reply " .. textutils.serialise(reply))

rednet.broadcast("to all", "echo")
from, reply = rednet.receive("echo-reply", 10)
assert(from == id and reply == "to all", "the broadcast's reply " .. tostring(reply))
print("done")
]])
file:close()

local pipe = assert(io.popen("craftos -s /client.lua 2>&1"))
local output = pipe:read("a")
local _, how, code = pipe:close()
if how ~= "exit" or code ~= 0 or not output:find("done", 1, true) then
    error("CraftOS: " .. tostring(how) .. " " .. tostring(code) .. "\n" .. output)
end
