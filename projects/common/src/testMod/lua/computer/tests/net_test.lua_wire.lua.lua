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

--- Send `message` every half second until a datagram that `accept` takes arrives (at most `tries` times, 40).
local function ask(socket, message, port, address, accept, tries)
    local heard, from
    local function onMessage(m, rinfo)
        if heard == nil and accept(m) then heard, from = m, rinfo end
    end
    socket:on("message", onMessage)
    for _ = 1, tries or 40 do
        socket:send(message, port, address, function() end)
        async.sleep(500)
        if heard ~= nil then break end
    end
    socket:off("message", onMessage)
    check(heard ~= nil, "no answer to " .. require("json").encode(message))
    return heard, from
end

local done = false
local socket = dgram.createSocket("udp4")
socket:on("message", function(message, rinfo)
    if type(message) ~= "table" then return end
    if message.kind == "hello" then
        local list = message.list
        local isList = type(list) == "table" and #list == 2 and list[1] == 1 and list[2] == 2
        socket:send({ kind = "hello back", got = message, luaSawList = isList }, rinfo.port, rinfo.address)
    elseif message.kind == "done" then
        done = true
        socket:send({ kind = "bye" }, rinfo.port, rinfo.address)
    end
end)
async.await(1, function(callback) socket:bind(6100, callback) end)

rednet.host("chat", "lualobby")
rednet.on("message", function(m)
    if m.protocol == "p" then rednetAsync.send(m.sender, { n = m.message.n + 1 }, "p") end
end)

-- Tell the JS side this side is ready (netd, hosts and sockets run) until it answers: a cold start takes real time,
-- while the timers count game ticks, which run faster here.
while not fs.existsSync("/netd-ready") do async.sleep(100) end
ask(socket, { kind = "ready" }, 6100, "13", function(m) return type(m) == "table" and m.kind == "go" end, 2000)

-- dgram to the JS computer by its hostname (a Lua query, answered by the JS computer's netd).
--- Datagrams can still be lost: ask again until it answers.
local function retry(attempt)
    for _ = 1, 20 do
        local ok, result = pcall(attempt)
        if ok and result ~= nil then return result end
    end
    return nil
end

local found = retry(function() return dnsAsync.lookup("jsbox", { timeout = 2 }) end)
eq("13", found and found.address)
local pong, from = ask(socket, { kind = "ping", list = { 3, 4 }, nested = { flag = false } }, 6100, "jsbox",
    function(m) return type(m) == "table" and m.kind == "pong" end)
eq("13", from.address)
eq(6100, from.port)
eq(nil, from.distance, "a wired network has no distance")
eq(true, pong.isArray, "a Lua list arrives as a JS array")
eq(2, #pong.got.list)
eq(3, pong.got.list[1])
eq(4, pong.got.list[2])
eq(false, pong.got.nested.flag)

-- rednet with the JS computer: its hosted name, a message and its answer.
eq(13, retry(function() return rednetAsync.lookup("chat", "jslobby", { timeout = 2 }) end))
local answer
for _ = 1, 20 do
    eq(true, rednetAsync.send("jsbox", { n = 10 }, "q"))
    answer = rednetAsync.receive({ protocol = "q", timeout = 1 })
    if answer ~= nil then break end
end
check(answer ~= nil, "no answer by rednet")
eq(13, answer.sender)
eq(11, answer.message.n)

-- The JS computer's GPS host answers.
local gpsSocket = dgram.createSocket("udp4")
gpsSocket:setBroadcast(true)
gpsSocket:setTTL(0)
async.await(1, function(callback) gpsSocket:bind(0, callback) end)
local position, gpsFrom = ask(gpsSocket, { gps = "locate" }, 65534, dgram.BROADCAST,
    function(m) return type(m) == "table" and m.gps == "position" and m.x == 2004 end)
eq("13", gpsFrom.address)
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
