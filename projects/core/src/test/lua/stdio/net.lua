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
local net = require("internal/net")
local REDNET_PORT = require("internal/rednet").REDNET_PORT

local function sleep(ms) async.sleep(ms) end
local id = system.getComputerID()

-- ── hostname ──
eq(hostname.hostname(), "computer-" .. id)
system.setComputerLabel("My Lab")
eq(hostname.hostname(), "My-Lab", "the label, blanks become -")
hostname.setHostname("door")
eq(os_.hostname(), "door", "os.hostname reads /etc/hostname")
eq(fs.readFileSync("/etc/hostname", "utf8"), "door\n")
for _, bad in ipairs({ "not valid", "42", "localhost", "Broadcast" }) do
    ok(not pcall(hostname.setHostname, bad), bad .. " is no hostname")
end
fs.writeFileSync("/etc/hostname", "# comment\n\n  Gate  \n")
eq(hostname.hostname(), "Gate", "first line that is no comment")

-- ── dns ──
fs.writeFileSync("/etc/hosts", "# static\n7 mill lumber  # alias\nxx broken\n9 Mill\n")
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
fs.writeFileSync("/echo.js", [[
    const dgram = require('dgram'), fs = require('fs');
    const socket = dgram.createSocket('udp4');
    socket.on('message', (msg, rinfo) => {
        socket.send({ got: msg, from: rinfo.address, port: rinfo.port, kind: Array.isArray(msg.list) ? 'array' : typeof msg.list }, rinfo.port, rinfo.address, () => socket.close());
    });
    socket.bind(7000, () => fs.writeFileSync('/echo-ready', 'yes'));
]])
local echo = child_process.spawn("/echo.js")
for _ = 1, 100 do
    if fs.existsSync("/echo-ready") then break end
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

-- ── rednet over the loopback: a raw socket plays the other program ──
local remote = dgram.udp()
remote:setoption("reuseaddr", true)
remote:setsockname(0)
eq(rednetAsync.receive(0.1), nil, "receive(timeout), as CC's")
remote:sendto({ rednet = "msg", protocol = "a", message = "first" }, tostring(id), REDNET_PORT)
remote:sendto({ rednet = "msg", protocol = "b", message = { n = 2 } }, tostring(id), REDNET_PORT)
sleep(100)
local bSender, bMessage, bProtocol, bDistance = rednetAsync.receive("b", 1)
eq({ bSender, bProtocol, bDistance }, { id, "b", nil }, "several results, as CC's")
eq(bMessage.n, 2)
eq(select(2, rednet.receive(nil, 1)), "first", "rednet waits in the task too")
eq(rednetAsync.receive(nil, 0.05), nil, "the queue is empty")

local heard = {}
local function listener(sender, message, protocol) heard[#heard + 1] = { sender, message, protocol } end
rednet.on("message", listener)
remote:sendto({ rednet = "msg", message = "x" }, tostring(id), REDNET_PORT)
sleep(100)
eq(heard, { { id, "x" } })
rednet.off("message", listener)
throws(function() rednet.on("other", listener) end, "ERR_INVALID_ARG_VALUE")

local pending = async.run(function() return select(2, rednetAsync.receive(nil, 2, id)) end)
remote:sendto({ rednet = "msg", message = "later" }, tostring(id), REDNET_PORT)
eq(async.await(pending), "later", "a waiting receive is served as the message arrives")

rednet.host("chat", "lobby")
eq(rednetAsync.lookup("chat", "lobby", { timeout = 0.1 }), id, "this computer hosts it")
eq(rednetAsync.lookup("chat", "nobody", { timeout = 0.1 }), nil)
eq({ rednetAsync.lookup("chat", nil, { timeout = 0.1 }) }, { id })
remote:sendto({ rednet = "lookup", protocol = "chat", name = "lobby" }, tostring(id), REDNET_PORT)
local hostAnswer = remote:receivefrom(1)
eq(hostAnswer.rednet, "host")
eq(hostAnswer.name, "lobby")
rednet.unhost("chat")
eq(rednetAsync.lookup("chat", "lobby", { timeout = 0.1 }), nil)
remote:close()

eq(rednetAsync.send(99, "x"), false, "no modem")
eq(rednetAsync.send("nowhere-at-all", "x"), false)
throws(function() rednet.send({}, "x") end, "ERR_INVALID_ARG_TYPE", "a misuse raises")
eq(rednetAsync.broadcast("x"), false)

local function fakeHost(src, name)
    local packet = net.makePacket(id, 1024, REDNET_PORT, { rednet = "host", protocol = "chat", name = name }, 0)
    packet.src = src
    net.loopback(packet, 0)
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
eq(gpsAsync.GPS_PORT, 65534)
