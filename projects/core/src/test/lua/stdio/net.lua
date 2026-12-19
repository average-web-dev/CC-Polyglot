-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/net.ts on one computer without modems: hostnames, dns (static), dgram over the loopback (also to
-- and from a JS program), rednet and the GPS arithmetic. Several computers are the gametest Net_Test.Lua.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local os_ = require("os")
local json = require("json")
local system = require("system")
local async = require("internal/async")
local child_process = require("child_process")
local dgram = require("dgram")
local dns = require("dns")
local dnsAsync = require("dns/async")
local rednet = require("rednet")
local rednetAsync = require("rednet/async")
local gpsAsync = require("gps/async")
local hostname = require("internal/hostname")
local gps = require("internal/gps")
local LOOPBACK = require("internal/rednet").LOOPBACK

local function sleep(ms) async.sleep(ms) end
local id = system.getComputerID()

-- ── hostname ──
eq(hostname.hostname(), "computer-" .. id)
system.setComputerLabel("My Lab")
eq(hostname.hostname(), "My-Lab", "the label, blanks become -")
hostname.setHostname("door")
eq(os_.hostname(), "door", "os.hostname reads /etc/hostname")
eq(fs.readFile("/etc/hostname"), "door\n")
for _, bad in ipairs({ "not valid", "42", "localhost", "Broadcast" }) do
    ok(not pcall(hostname.setHostname, bad), bad .. " is no hostname")
end
fs.writeFile("/etc/hostname", "# comment\n\n  Gate  \n")
eq(hostname.hostname(), "Gate", "first line that is no comment")

-- ── dns ──
fs.writeFile("/etc/hosts", "# static\n7 mill lumber  # alias\nxx broken\n9 Mill\n")
eq(dnsAsync.toip("12"), 12, "ids resolve to themselves")
eq(dnsAsync.toip("localhost"), id)
eq(dnsAsync.toip("gate"), id, "own hostname, any case")
eq(dnsAsync.toip("MILL"), 7, "hosts file, first entry wins")
eq({ dns.toip("lumber") }, { 7, { name = "lumber", ids = { 7 } } })
eq(select(2, dns.toip("mill", { all = true })).ids, { 7 })
eq(dns.async, dnsAsync)
eq(dns.gethostname(), "Gate")
eq(dnsAsync.gethostname(), "Gate")
local none, notFound = dns.toip("nowhere", { timeout = 0.1 })
eq(none, nil, "an unknown name: nil and the error")
eq(notFound.code, "ENOTFOUND")
eq(notFound.message, "getaddrinfo ENOTFOUND nowhere")
eq(notFound.hostname, "nowhere")
throws(function() dns.toip("mill", 3) end, "ERR_INVALID_ARG_TYPE", "a misuse raises")
throws(function() dns.toip(nil) end, "ERR_INVALID_ARG_TYPE")

-- ── dgram on the loopback (LuaSocket's form, L7 M3) ──
local receiver = dgram.udp()
eq(receiver:setsockname(5000), true)
eq({ receiver:getsockname() }, { tostring(id), 5000 })

local sender = dgram.udp()
eq(sender:sendto("hello", tostring(id), 5000), 5, "an unbound socket binds a free port; the size")
local text, fromAddress, fromPort, info = receiver:receivefrom(1)
eq(text, "hello")
eq(fromAddress, tostring(id))
eq(info, { size = 5, broadcast = false })
ok(fromPort >= 49152, "an unbound sender binds an ephemeral port")
eq(select(2, sender:getsockname()), fromPort)

sender:sendto({ list = { 1, "two", { three = 3 } } }, "gate", 5000)
eq(receiver:receivefrom(1).list, { 1, "two", { three = 3 } }, "structured values, a name as the address")

local notSent, cloneError = sender:sendto({ f = print }, tostring(id), 5000)
eq(notSent, nil)
eq(cloneError.name, "DataCloneError")

receiver:sendto("pong", fromAddress, fromPort)
eq(sender:receivefrom(1), "pong", "a reply goes to the sender's port")

-- Datagrams wait in the queue until they are read; a waiting receivefrom gets the next one as it arrives.
sender:sendto("one", tostring(id), 5000)
sender:sendto("two", tostring(id), 5000)
sleep(100)
eq(receiver:receivefrom(0), "one")
eq(receiver:receivefrom(0), "two")
local nothing, timedOut = receiver:receivefrom(0)
eq(nothing, nil)
eq(timedOut.code, "ETIMEDOUT")
receiver:settimeout(0.05)
eq(select(2, receiver:receivefrom()).code, "ETIMEDOUT", "settimeout's timeout")
receiver:settimeout(nil)
local order = {}
local waiting = async.run(function()
    local message = receiver:receivefrom()
    order[#order + 1] = "received"
    return message
end)
async.checkpoint()
order[#order + 1] = "other task"
sender:sendto("later", tostring(id), 5000)
eq(async.await(waiting), "later")
eq(order, { "other task", "received" }, "receivefrom without a timeout lets the other tasks go on")

local denied, deniedErr = sender:sendto("x", dgram.BROADCAST, 5000)
eq(denied, nil)
eq(deniedErr.code, "EACCES")
eq(sender:setoption("broadcast", true), true)
local noModem, noModemErr = sender:sendto("all", dgram.BROADCAST, 5000)
eq(noModem, nil)
eq(noModemErr.code, "ENETUNREACH", "a broadcast needs a modem too")
local all, _, _, allInfo = receiver:receivefrom(1)
eq(all, "all", "but this computer's sockets get it")
eq(allInfo.broadcast, true)
eq(select(2, sender:receivefrom(0.1)).code, "ETIMEDOUT", "a socket does not receive its own broadcast")

local busy = dgram.udp()
local notBound, busyError = busy:setsockname(5000)
eq(notBound, nil)
eq(busyError.code, "EADDRINUSE")
busy:close()
throws(function() sender:sendto("x", "1", 0) end, "ERR_SOCKET_BAD_PORT")
throws(function() receiver:setsockname(5002) end, "ERR_SOCKET_ALREADY_BOUND")
throws(function() dgram.udp():receivefrom() end, "ERR_SOCKET_DGRAM_NOT_RUNNING", "receivefrom needs setsockname")
throws(function() sender:setoption("color", true) end, "ERR_INVALID_ARG_VALUE")
throws(function() sender:setoption("reuseaddr", true) end, "ERR_SOCKET_ALREADY_BOUND")
eq(select(2, dgram.udp():getsockname()).code, "ERR_SOCKET_DGRAM_NOT_RUNNING")
eq(select(2, sender:sendto("x", "99", 5000)).code, "ENETUNREACH")
eq(select(2, sender:sendto("x", "nowhere-at-all", 5000)).code, "ENOTFOUND")

local shared1, shared2 = dgram.udp(), dgram.udp()
shared1:setoption("reuseaddr", true)
shared2:setoption("reuseaddr", true)
eq(shared1:setsockname(5001), true)
eq(shared2:setsockname(5001), true)
sender:sendto("both", tostring(id), 5001)
eq(shared1:receivefrom(1), "both")
eq(shared2:receivefrom(1), "both")
shared1:close()
shared2:close()

-- Closing frees the port and ends a waiting receivefrom.
local closing = async.run(function() return select(2, receiver:receivefrom()) end)
async.checkpoint()
eq(receiver:close(), true)
eq(async.await(closing).code, "ECLOSED")
eq(select(2, receiver:receivefrom()).code, "ECLOSED")
throws(function() receiver:sendto("x", "1", 5000) end, "ERR_SOCKET_DGRAM_NOT_RUNNING")
local reused = dgram.udp()
eq(reused:setsockname(5000), true, "the port is free again")
reused:close()

-- A JS program on the same computer: the same datagrams both ways.
fs.writeFile("/echo.js", [[
    const dgram = require('dgram'), fs = require('fs');
    const socket = dgram.createSocket('udp4');
    socket.on('message', (msg, rinfo) => {
        socket.send({ got: msg, from: rinfo.address, port: rinfo.port, kind: Array.isArray(msg.list) ? 'array' : typeof msg.list }, rinfo.port, rinfo.address, () => socket.close());
    });
    socket.bind(7000, () => fs.writeFileSync('/echo-ready', 'yes'));
]])
local echo = child_process.spawn("/echo.js")
for _ = 1, 100 do
    if fs.exists("/echo-ready") then break end
    sleep(50)
end
sender:sendto({ list = { 1, 2 }, name = "lua" }, tostring(id), 7000)
local reply = sender:receivefrom(5)
eq(reply.kind, "array", "a Lua list is a JS array")
eq(reply.got.name, "lua")
eq(reply.got.list, { 1, 2 }, "and back as a list")
eq(reply.from, tostring(id))
eq(reply.port, select(2, sender:getsockname()))
async.await(1, function(callback) echo:on("close", callback) end)
sender:close()

-- ── rednet over the loopback: messages of "other programs" are emitted as they would arrive (CC's wire) ──
local nextMessageId = 1000
local function arrive(sender, message, protocol, messageId)
    if messageId == nil then
        nextMessageId = nextMessageId + 1
        messageId = nextMessageId
    end
    system.emit(LOOPBACK, { nMessageID = messageId, nRecipient = id, nSender = sender, message = message, sProtocol = protocol })
end

eq(rednetAsync.receive(0.1), nil, "receive(timeout), as CC's")
arrive(5, "first", "a")
arrive(5, { [1] = "one", n = 2 }, "b")
sleep(100)
local bSender, bMessage, bProtocol, bDistance = rednetAsync.receive("b", 1)
eq({ bSender, bProtocol, bDistance }, { 5, "b", nil }, "several results, as CC's")
eq(bMessage, { [1] = "one", n = 2 })
eq(select(2, rednet.receive(nil, 1)), "first", "rednet waits in the task too")
eq(rednetAsync.receive(nil, 0.05), nil, "the queue is empty")

arrive(5, "once", nil, 77)
arrive(5, "once", nil, 77)
system.emit(LOOPBACK, { nMessageID = 78, nRecipient = id + 1, nSender = 5, message = "other" })
system.emit(LOOPBACK, { nMessageID = 79, nRecipient = id, message = "no sender" })
sleep(100)
eq(select(2, rednetAsync.receive(nil, 0.1)), "once")
eq(rednetAsync.receive(nil, 0.05), nil, "copies, other computers' and malformed messages are dropped")

local heard = {}
local function listener(sender, message, protocol) heard[#heard + 1] = { sender, message, protocol } end
rednet.on("message", listener)
arrive(5, "x")
sleep(100)
eq(heard, { { 5, "x" } })
rednet.off("message", listener)
throws(function() rednet.on("other", listener) end, "ERR_INVALID_ARG_VALUE")

local pending = async.run(function() return select(2, rednetAsync.receive(nil, 2, 6)) end)
arrive(5, "not from 6")
arrive(6, "later")
eq(async.await(pending), "later", "a waiting receive is served as the message arrives")
eq(select(2, rednetAsync.receive(nil, 0.1)), "not from 6")

eq(rednetAsync.send(id, { to = "me" }, "self"), true)
local selfSender, selfMessage = rednetAsync.receive("self", 1)
eq({ selfSender, selfMessage }, { id, { to = "me" } }, "a message to this computer comes back")

rednet.host("chat", "lobby")
eq(rednetAsync.lookup("chat", "lobby", { timeout = 0.1 }), id, "this computer hosts it")
eq(rednetAsync.lookup("chat", "nobody", { timeout = 0.1 }), nil)
eq({ rednetAsync.lookup("chat", nil, { timeout = 0.1 }) }, { id })
while rednetAsync.receive("dns", 0.05) ~= nil do end
arrive(id, { sType = "lookup", sProtocol = "chat", sHostname = "lobby" }, "dns")
eq(select(2, rednetAsync.receive("dns", 1)).sType, "lookup", "a request is a message of protocol dns, as in CC")
eq(select(2, rednetAsync.receive("dns", 1)), { sType = "lookup response", sProtocol = "chat", sHostname = "lobby" })
rednet.unhost("chat")
eq(rednetAsync.lookup("chat", "lobby", { timeout = 0.1 }), nil)

eq(rednetAsync.send(99, "x"), false, "no modem")
eq(rednetAsync.send("nowhere-at-all", "x"), false)
throws(function() rednet.send({}, "x") end, "ERR_INVALID_ARG_TYPE", "a misuse raises")
throws(function() rednet.send(1.5, "x") end, "ERR_OUT_OF_RANGE", "a fraction is no computer id")
eq(rednetAsync.broadcast("x"), false)
eq({ rednet.CHANNEL_BROADCAST, rednet.CHANNEL_REPEAT, rednet.MAX_ID_CHANNELS }, { 65535, 65533, 65500 })

local function fakeHost(src, name)
    arrive(src, { sType = "lookup response", sProtocol = "chat", sHostname = name }, "dns")
end
local everyone = async.run(function() return { rednetAsync.lookup("chat", nil, { timeout = 0.3 }) } end)
fakeHost(9, "b")
fakeHost(7, "a")
fakeHost(7, "a again")
eq(async.await(everyone), { 7, 9 }, "without a name: all hosts, once each, by id")

-- ── GPS ──
local function fixAt(target, p)
    return { p = p, d = math.sqrt((p[1] - target[1]) ^ 2 + (p[2] - target[2]) ^ 2 + (p[3] - target[3]) ^ 2) }
end
local me = { 10, 70, -20 }
local hosts = { { 0, 64, 0 }, { 30, 64, 0 }, { 0, 64, 30 }, { 15, 90, 15 } }
local fixes = {}
for i, p in ipairs(hosts) do fixes[i] = fixAt(me, p) end
eq(#gps.trilaterate(fixes[1], fixes[2], fixes[3]), 2, "three hosts in a plane: two mirrored answers")
eq(gps.solve(fixes), { me }, "a fourth host decides")
eq(gps.solve({ fixes[1], fixes[2] }), nil)
eq(#gps.trilaterate(fixAt(me, { 0, 0, 0 }), fixAt(me, { 1, 0, 0 }), fixAt(me, { 2, 0, 0 })), 0, "collinear")
local wrongFourth = { fixes[1], fixes[2], fixes[3], { p = hosts[4], d = fixes[4].d + 3 } }
eq(gps.solve(wrongFourth), "inconsistent")
eq(gpsAsync.locate({ timeout = 0.1 }), nil, "no hosts, no position")
eq(gpsAsync.CHANNEL_GPS, 65534)
