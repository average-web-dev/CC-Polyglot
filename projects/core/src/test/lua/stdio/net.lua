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

-- ── dgram on the loopback ──
local function onceMessage(socket)
    return function()
        return async.await(1, function(callback) socket:once("message", callback) end)
    end
end

local receiver = dgram.createSocket("udp4")
async.await(1, function(callback) receiver:bind(5000, callback) end)
eq(receiver:address().port, 5000)
eq(receiver:address().address, tostring(id))

local sender = dgram.createSocket("udp4")
local incoming = async.run(onceMessage(receiver))
sender:send("hello", 5000, tostring(id))
local text, from = async.await(incoming)
eq(text, "hello")
eq(from.address, tostring(id))
eq(from.family, "computer")
eq(from.size, 5)
eq(from.distance, nil)
eq(from.broadcast, false)
ok(from.port >= 49152, "an unbound sender binds an ephemeral port")

incoming = async.run(onceMessage(receiver))
sender:send({ list = { 1, "two", { three = 3 } } }, 5000, "gate")
local object = async.await(incoming)
eq(object.list, { 1, "two", { three = 3 } }, "structured values, a name as the address")

local cloneError = async.await(1, function(callback) sender:send({ f = print }, 5000, tostring(id), callback) end)
eq(cloneError.name, "DataCloneError")

incoming = async.run(onceMessage(sender))
receiver:send("pong", from.port, from.address)
eq(async.await(incoming), "pong", "a reply goes to the sender's port")

incoming = async.run(onceMessage(receiver))
local sendErr, bytes = async.await(1, function(callback) sender:send("0123456789", 3, 3, 5000, tostring(id), callback) end)
eq(sendErr, nil)
eq(bytes, 3)
eq(async.await(incoming), "234", "offset (from 1) and length")

local denied = async.await(1, function(callback) sender:send("x", 5000, dgram.BROADCAST, callback) end)
eq(denied.code, "EACCES")
sender:setBroadcast(true)
incoming = async.run(onceMessage(receiver))
local echoed = false
sender:once("message", function() echoed = true end)
local noModem = async.await(1, function(callback) sender:send("all", 5000, dgram.BROADCAST, callback) end)
eq(noModem.code, "ENETUNREACH", "a broadcast needs a modem too")
eq(async.await(incoming), "all", "but this computer's sockets get it")
sleep(100)
eq(echoed, false, "a socket does not receive its own broadcast")

local busy = dgram.createSocket("udp4")
local busyError = async.await(1, function(callback)
    busy:on("error", callback)
    busy:bind(5000)
end)
eq(busyError.code, "EADDRINUSE")
busy:close()
throws(function() sender:send("x", 0, "1") end, "ERR_SOCKET_BAD_PORT")
throws(function() dgram.createSocket("udp4"):address() end, "ERR_SOCKET_DGRAM_NOT_RUNNING")
eq(async.await(1, function(callback) sender:send("x", 5000, "99", callback) end).code, "ENETUNREACH")
eq(async.await(1, function(callback) sender:send("x", 5000, "nowhere-at-all", callback) end).code, "ENOTFOUND")

local shared1 = dgram.createSocket({ type = "udp4", reuseAddr = true })
local shared2 = dgram.createSocket({ type = "udp4", reuseAddr = true })
shared1:bind(5001)
shared2:bind(5001)
local heard1, heard2 = async.run(onceMessage(shared1)), async.run(onceMessage(shared2))
sender:send("both", 5001, tostring(id))
eq(async.await(heard1), "both")
eq(async.await(heard2), "both")

async.await(1, function(callback) receiver:close(callback) end)
throws(function() receiver:address() end, "ERR_SOCKET_DGRAM_NOT_RUNNING")
throws(function() receiver:send("x", 5000, "1") end, "ERR_SOCKET_DGRAM_NOT_RUNNING")
shared1:close()
shared2:close()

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
incoming = async.run(onceMessage(sender))
sender:send({ list = { 1, 2 }, name = "lua" }, 7000, tostring(id))
local reply = async.await(incoming)
eq(reply.kind, "array", "a Lua list is a JS array")
eq(reply.got.name, "lua")
eq(reply.got.list, { 1, 2 }, "and back as a list")
eq(reply.from, tostring(id))
eq(reply.port, sender:address().port)
async.await(1, function(callback) echo:on("close", callback) end)
sender:close()

-- ── rednet over the loopback: a raw socket plays the other program ──
local remote = dgram.createSocket({ type = "udp4", reuseAddr = true })
remote:bind(0)
eq(rednetAsync.receive(0.1), nil, "receive(timeout), as CC's")
remote:send({ rednet = "msg", protocol = "a", message = "first" }, REDNET_PORT, tostring(id))
remote:send({ rednet = "msg", protocol = "b", message = { n = 2 } }, REDNET_PORT, tostring(id))
sleep(100)
local bSender, bMessage, bProtocol, bDistance = rednetAsync.receive("b", 1)
eq({ bSender, bProtocol, bDistance }, { id, "b", nil }, "several results, as CC's")
eq(bMessage.n, 2)
eq(select(2, rednet.receive(nil, 1)), "first", "rednet waits in the task too")
eq(rednetAsync.receive(nil, 0.05), nil, "the queue is empty")

local heard = {}
local function listener(sender, message, protocol) heard[#heard + 1] = { sender, message, protocol } end
rednet.on("message", listener)
remote:send({ rednet = "msg", message = "x" }, REDNET_PORT, tostring(id))
sleep(100)
eq(heard, { { id, "x" } })
rednet.off("message", listener)
throws(function() rednet.on("other", listener) end, "ERR_INVALID_ARG_VALUE")

local pending = async.run(function() return select(2, rednetAsync.receive(nil, 2, id)) end)
remote:send({ rednet = "msg", message = "later" }, REDNET_PORT, tostring(id))
eq(async.await(pending), "later", "a waiting receive is served as the message arrives")

rednet.host("chat", "lobby")
eq(rednetAsync.lookup("chat", "lobby", { timeout = 0.1 }), id, "this computer hosts it")
eq(rednetAsync.lookup("chat", "nobody", { timeout = 0.1 }), nil)
eq({ rednetAsync.lookup("chat", nil, { timeout = 0.1 }) }, { id })
local answer = async.run(onceMessage(remote))
remote:send({ rednet = "lookup", protocol = "chat", name = "lobby" }, REDNET_PORT, tostring(id))
local hostAnswer = async.await(answer)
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
