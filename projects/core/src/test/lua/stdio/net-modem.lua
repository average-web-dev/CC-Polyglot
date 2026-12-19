-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/net-modem.ts: the network layer with modems (a wireless one on top, a wired one on the left;
-- FakeModem): what goes out, what arrives (distances, foreign modems, copies), reopening and full channels; rednet and
-- gps in CC: Tweaked's wire format.

local prelude = require("/prelude")
local eq = prelude.eq
local fs = require("fs")
local peripheral = require("peripheral")
local system = require("system")
local async = require("async")
local dgram = require("dgram")
local rednet = require("rednet")
local rednetAsync = require("rednet/async")
local rednetCore = require("internal/rednet")
local gpsCore = require("internal/gps")

local CHANNEL = 65533
local top = peripheral.getDeviceOn("top")
local left = peripheral.getDeviceOn("left")
local id = system.getComputerID()

local function sent(modem) return peripheral.call(modem, "sent") end
local function isOpen(modem) return peripheral.call(modem, "isOpen", CHANNEL) end

local socket = dgram.udp()
eq(socket:setsockname(5000), true)
eq(isOpen(top), true)
eq(isOpen(left), true)

fs.mkdir("/etc", { recursive = true })
fs.writeFile("/etc/hosts", "7 seven\n")
eq(socket:sendto("by name", "seven", 5000), 7)
for _, modem in ipairs({ top, left }) do
    local list = sent(modem)
    local packet = list[#list]
    eq(packet.dst, 7)
    eq(packet.dport, 5000)
    eq(packet.dgram, 1)
    eq(packet.ttl, 8)
    eq(packet.data, "by name")
end

-- A wireless modem reports the distance, a wired one's is none; a modem that is not ours is ignored; a copy over the
-- second modem is dropped.
local function deliver(via, name, packetId, data)
    local packet = { dgram = 1, src = 7, dst = id, sport = 1, dport = 5000, id = packetId, ttl = 0, data = data }
    peripheral.call(via, "deliver", name, CHANNEL, packet, 12)
end
deliver(top, top, 1, "wireless")
deliver(left, left, 2, "wired")
deliver(top, "modem_99", 3, "foreign")
deliver(left, left, 1, "a copy of the first")
async.sleep(300)
local heard = {}
while true do
    local message, _, _, info = socket:receivefrom(0)
    if message == nil then break end
    heard[#heard + 1] = { message, info.distance or "none" }
end
eq(heard, { { "wireless", 12 }, { "wired", "none" } })

peripheral.call(top, "closeAll")
eq(isOpen(top), false)
async.sleep(5600)
eq(isOpen(top), true, "opened again")
socket:close()

for _, modem in ipairs({ top, left }) do
    peripheral.call(modem, "closeAll")
    peripheral.call(modem, "setFull", true)
end
local full = dgram.udp()
local notBound, err = full:setsockname(5001)
eq(notBound, nil)
eq(err.code, "ENOBUFS")
eq(full:getsockname(), nil, "a socket whose channel did not open is not bound")
local unbound = dgram.udp()
eq(select(2, unbound:sendto("x", "7", 5001)).code, "ENOBUFS")
unbound:close()

-- ── rednet in CC's wire format ──
local REPEAT, BROADCAST, GPS = 65533, 65535, 65534
local function tx(modem) return peripheral.call(modem, "transmissions") end
local function channels(modem)
    local out = {}
    for i, t in ipairs(tx(modem)) do out[i] = { t[1], t[2] } end
    return out
end
for _, modem in ipairs({ top, left }) do
    peripheral.call(modem, "setFull", false)
    peripheral.call(modem, "clearSent")
end

eq(rednetAsync.send(65507, { n = 1 }, "p"), true)
for _, modem in ipairs({ top, left }) do
    eq(channels(modem), { { 7, id % 65500 }, { REPEAT, id % 65500 } }, "the recipient's channel, then the repeat channel")
    local wire = tx(modem)[1][3]
    eq({ wire.nRecipient, wire.nSender, wire.sProtocol, wire.message }, { 65507, id, "p", { n = 1 } })
    eq(wire.nMessageID >= 1 and wire.nMessageID == math.floor(wire.nMessageID), true, "a CC message id")
end
eq(isOpen(top), true, "listening on the repeat channel")
peripheral.call(top, "clearSent")
eq(rednetAsync.broadcast("all"), true)
eq(channels(top), { { BROADCAST, id % 65500 }, { REPEAT, id % 65500 } })

local function cc(via, name, channel, messageId, recipient, message, protocol)
    peripheral.call(via, "deliverReply", name, channel, 9,
        { nMessageID = messageId, nRecipient = recipient, nSender = 9, message = message, sProtocol = protocol }, 12)
end
cc(top, top, REPEAT, 501, id, { "a", "b", n = 2 }, "cc")
cc(left, left, REPEAT, 501, id, "a copy")
cc(left, left, REPEAT, 502, BROADCAST, "wired broadcast")
cc(top, top, 9, 503, id, "not the repeat channel")
cc(top, "modem_99", REPEAT, 504, id, "foreign")
cc(top, top, REPEAT, 505, id + 1, "for another computer")
async.sleep(300)
eq({ rednetAsync.receive(0.1) }, { 9, { "a", "b", n = 2 }, "cc", 12 }, "number keys stay; a wireless distance")
eq({ rednetAsync.receive(0.1) }, { 9, "wired broadcast", nil, nil })
eq(rednetAsync.receive(0.1), nil)

rednet.host("chat", "lobby")
peripheral.call(top, "clearSent")
cc(top, top, REPEAT, 506, BROADCAST, { sType = "lookup", sProtocol = "chat" }, "dns")
async.sleep(300)
eq(channels(top), { { 9, id % 65500 }, { REPEAT, id % 65500 } }, "a CC request is answered to the asker")
local response = tx(top)[1][3]
eq({ response.nRecipient, response.sProtocol, response.message },
    { 9, "dns", { sType = "lookup response", sProtocol = "chat", sHostname = "lobby" } })
local found = async.run(function() return rednetAsync.lookup("remote", "there", { timeout = 2 }) end)
async.sleep(100)
local request
for _, t in ipairs(tx(top)) do if t[1] == BROADCAST then request = t[3] end end
eq(request.message, { sType = "lookup", sProtocol = "remote", sHostname = "there" })
cc(top, top, REPEAT, 507, id, { sType = "lookup response", sProtocol = "remote", sHostname = "there" }, "dns")
eq(async.await(found), 9)
rednet.unhost("chat")

local stopRelay = rednetCore.relay()
peripheral.call(top, "clearSent")
peripheral.call(left, "clearSent")
cc(top, top, REPEAT, 601, 65508, "pass me")
cc(left, left, REPEAT, 601, 65508, "pass me")
cc(top, top, REPEAT, 602, BROADCAST, "and me")
async.sleep(300)
eq(channels(left), { { REPEAT, 9 }, { 8, 9 }, { REPEAT, 9 }, { BROADCAST, 9 } }, "passed on once, the reply channel kept")
stopRelay()

-- ── gps in CC's wire format ──
local stopServing = gpsCore.serve({ 1, 2, 3 })
eq(peripheral.call(top, "isOpen", GPS), true)
peripheral.call(top, "clearSent")
peripheral.call(left, "clearSent")
peripheral.call(top, "deliverReply", top, GPS, 4321, "PING", 12)
peripheral.call(left, "deliverReply", left, GPS, 4321, "PING", 12)
peripheral.call(top, "deliverReply", top, GPS, 4321, "PONG", 12)
async.sleep(300)
eq(tx(top), { { 4321, GPS, { 1, 2, 3 } } }, "answered on the reply channel")
eq(#tx(left), 0, "a wired modem measures no distance: no answer")
stopServing()

for _, modem in ipairs({ top, left }) do peripheral.call(modem, "close", GPS) end
peripheral.call(top, "clearSent")
local located = async.run(function() return gpsCore.locate(2) end)
async.sleep(50)
eq(tx(top), { { GPS, GPS, "PING" } })
eq(peripheral.call(top, "isOpen", GPS), true)
local target = { 5, 6, 7 }
for _, host in ipairs({ { 15, 6, 7 }, { 5, 16, 7 }, { 5, 6, 17 }, { 15, 16, 17 } }) do
    local d = math.sqrt((host[1] - target[1]) ^ 2 + (host[2] - target[2]) ^ 2 + (host[3] - target[3]) ^ 2)
    peripheral.call(top, "deliverReply", top, GPS, GPS, host, d)
end
local result = async.await(located)
eq(result.hosts, 4)
eq({ result.point.x, result.point.y, result.point.z }, target)
eq(peripheral.call(top, "isOpen", GPS), false, "closed again")
