-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/net-modem.ts: the network layer with modems (a wireless one on top, a wired one on the left;
-- FakeModem): what goes out, what arrives (distances, foreign modems, copies), reopening and full channels.

local prelude = require("/prelude")
local eq = prelude.eq
local fs = require("fs")
local peripheral = require("peripheral")
local system = require("system")
local async = require("async")
local dgram = require("dgram")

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

fs.mkdirSync("/etc", { recursive = true })
fs.writeFileSync("/etc/hosts", "7 seven\n")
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
