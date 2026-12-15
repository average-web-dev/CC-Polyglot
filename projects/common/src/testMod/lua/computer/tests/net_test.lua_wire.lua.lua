-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Computer 14 ("luabox"), the Lua end of net_test.lua_wire.js: dgram, a hostname, rednet and a GPS answer between a
-- Lua and a JS computer, in both directions. This side asks the JS computer, answers its questions and ends once the
-- JS side says it is done.

local fs = require("fs")
local async = require("async")
local child_process = require("child_process")
local dgram = require("dgram")
local dnsAsync = require("dns/async")
local rednet = require("rednet")
local rednetAsync = require("rednet/async")
local hostname = require("internal/hostname")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local function check(value, message)
    if not value then error(message, 2) end
end

hostname.setHostname("luabox")
-- The OS's network daemon (JS) answers hostname queries for this computer; the test boots without the OS. Its sockets
-- are unref'd (the OS keeps itself alive), so the helper holds its process open.
fs.writeFileSync("/netd.js", "require('/rom/lib/internal/netd').start();\n"
    .. "require('fs').writeFileSync('/netd-ready', '');\n"
    .. "setInterval(() => {}, 60000);\n")
child_process.spawn("/netd.js", {}, { stdio = "ignore" })
-- Answers the JS computer's raw GPS question.
require("internal/gps").serve({ 1007, 1008, 1009 })

--- Send `message` every half second until `take(accept)` finds a datagram that `accept` takes (at most `tries`
--- times, 40): its message, address, port and info.
local function ask(socket, message, port, address, accept, take, tries)
    for _ = 1, tries or 40 do
        socket:sendto(message, address, port)
        async.sleep(500)
        local found = take(accept)
        if found ~= nil then return found[1], found[2], found[3], found[4] end
    end
    check(false, "no answer to " .. require("json").encode(message))
end

--- The first queued datagram of `socket` that `accept` takes (the ones before it are dropped), or nil.
local function receiveFrom(socket)
    return function(accept)
        while true do
            local message, address, port, info = socket:receivefrom(0)
            if message == nil then return nil end
            if accept(message) then return { message, address, port, info } end
        end
    end
end

-- The socket on 6100 answers the JS side's questions in a task of its own; the answers to this side's questions wait
-- in `inbox`.
local done = false
local inbox = {}
local socket = dgram.udp()
assert(socket:setsockname(6100))
async.run(function()
    while true do
        local message, address, port, info = socket:receivefrom()
        if message == nil then return end
        local kind = type(message) == "table" and message.kind or nil
        if kind == "hello" then
            local list = message.list
            local isList = type(list) == "table" and #list == 2 and list[1] == 1 and list[2] == 2
            socket:sendto({ kind = "hello back", got = message, luaSawList = isList }, address, port)
        elseif kind == "done" then
            done = true
            socket:sendto({ kind = "bye" }, address, port)
        else
            inbox[#inbox + 1] = { message, address, port, info }
        end
    end
end)
local function fromInbox(accept)
    while #inbox > 0 do
        local found = table.remove(inbox, 1)
        if accept(found[1]) then return found end
    end
    return nil
end

rednet.host("chat", "lualobby")
rednet.on("message", function(sender, message, protocol)
    if protocol == "p" then rednetAsync.send(sender, { n = message.n + 1 }, "p") end
end)

-- Tell the JS side this side is ready (netd, hosts and sockets run) until it answers: a cold start takes real time,
-- while the timers count game ticks, which run faster here.
while not fs.existsSync("/netd-ready") do async.sleep(100) end
ask(socket, { kind = "ready" }, 6100, "13", function(m) return type(m) == "table" and m.kind == "go" end, fromInbox, 2000)

-- dgram to the JS computer by its hostname (a Lua query, answered by the JS computer's netd).
--- Datagrams can still be lost: ask again until it answers.
local function retry(attempt)
    for _ = 1, 20 do
        local ok, result = pcall(attempt)
        if ok and result ~= nil then return result end
    end
    return nil
end

local found = retry(function() return dnsAsync.toip("jsbox", { timeout = 2 }) end)
eq(13, found)
local pong, fromAddress, fromPort, fromInfo = ask(socket, { kind = "ping", list = { 3, 4 }, nested = { flag = false } },
    6100, "jsbox", function(m) return type(m) == "table" and m.kind == "pong" end, fromInbox)
eq("13", fromAddress)
eq(6100, fromPort)
eq(nil, fromInfo.distance, "a wired network has no distance")
eq(true, pong.isArray, "a Lua list arrives as a JS array")
eq(2, #pong.got.list)
eq(3, pong.got.list[1])
eq(4, pong.got.list[2])
eq(false, pong.got.nested.flag)

-- rednet with the JS computer: its hosted name, a message and its answer.
eq(13, retry(function() return rednetAsync.lookup("chat", "jslobby", { timeout = 2 }) end))
local answerer, answer
for _ = 1, 20 do
    eq(true, rednetAsync.send("jsbox", { n = 10 }, "q"))
    answerer, answer = rednetAsync.receive("q", 1)
    if answerer ~= nil then break end
end
check(answerer ~= nil, "no answer by rednet")
eq(13, answerer)
eq(11, answer.n)

-- The JS computer's GPS host answers.
local gpsSocket = dgram.udp()
gpsSocket:setoption("broadcast", true)
gpsSocket:setoption("ttl", 0)
assert(gpsSocket:setsockname(0))
local position, gpsAddress = ask(gpsSocket, { gps = "locate" }, 65534, dgram.BROADCAST,
    function(m) return type(m) == "table" and m.gps == "position" and m.x == 2004 end, receiveFrom(gpsSocket))
eq("13", gpsAddress)
eq(2005, position.y)
eq(2006, position.z)
gpsSocket:close()

for _ = 1, 120 do
    if done then break end
    async.sleep(500)
end
check(done, "the JS side did not finish")
-- Let the "bye" go out.
async.sleep(500)
process.exit(0)
