-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Computer 24, the CraftOS client beside the JS OS (20.7): CC's gps.locate with two CraftOS hosts and two JS ones finds
-- its modem (4, 2, 4); CC's rednet finds the JS host "beta" (computer 23), which echoes a table (its number keys stay
-- numbers) and a broadcast.

local file = assert(io.open("/client.lua", "w"))
file:write([[
rednet.open(peripheral.getName(peripheral.find("modem")))

-- The hosts start cold: wait for them.
local x, y, z
for _ = 1, 120 do
    x, y, z = gps.locate(1)
    if x then break end
end
assert(x, "no position")
assert(x == 4 and y == 2 and z == 4, "the position " .. x .. " " .. y .. " " .. z)

local id
for _ = 1, 60 do
    id = rednet.lookup("echo", "beta")
    if id then break end
end
assert(id == 23, "lookup: " .. tostring(id))
-- The CraftOS host hosts once CC's rednet.host has looked for its name (two seconds): ask until both answer.
local hosts
for _ = 1, 30 do
    hosts = { rednet.lookup("echo") }
    table.sort(hosts)
    if #hosts == 2 then break end
end
assert(#hosts == 2 and hosts[1] == 20 and hosts[2] == 23, "the hosts of echo: " .. textutils.serialise(hosts))

local function replyFrom(sender)
    while true do
        local from, reply = rednet.receive("echo-reply", 10)
        assert(from, "no reply")
        if from == sender then return reply end
    end
end

rednet.send(id, { 1, 2, n = 2, [5] = "x", name = "keys" }, "echo")
local reply = replyFrom(id)
assert(reply[1] == 1 and reply[2] == 2 and reply.n == 2 and reply[5] == "x" and reply["1"] == nil and reply.name == "keys",
    "the reply " .. textutils.serialise(reply))

rednet.broadcast("to all", "echo")
assert(replyFrom(id) == "to all", "the broadcast's reply")
print("done")
]])
file:close()

local pipe = assert(io.popen("craftos -s /client.lua 2>&1"))
local output = pipe:read("a")
local _, how, code = pipe:close()
if how ~= "exit" or code ~= 0 or not output:find("done", 1, true) then
    error("CraftOS: " .. tostring(how) .. " " .. tostring(code) .. "\n" .. output)
end
