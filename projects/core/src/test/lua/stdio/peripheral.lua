-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of src/test/ts/stdio/peripheral.ts: devices by id, UUID, side or /dev path. Run by StdioLuaLibraryTest
-- with a hub on the top (which attaches `thing_7`), a thing on the left and a device with slots on the bottom; the
-- root process (the runner) names the devices in /dev, as the OS does.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local peripheral = require("peripheral")
local fs = require("fs")
local timers = require("timers/async")
local child_process = require("child_process")

local function ids(devices)
    local out = {}
    for i, device in ipairs(devices) do out[i] = device.id end
    return out
end

-- The native functions, by id or side.
eq(peripheral.getNames(), { "hub_top", "slots_bottom", "thing_7", "thing_left" })
eq(peripheral.getDeviceOn("left"), "thing_left")
eq(peripheral.isPresent("thing_7"), true)
eq(peripheral.isPresent("left"), true, "a side")
eq(peripheral.isPresent("/dev/nothing0"), false)
eq(peripheral.call("thing_7", "which"), "hub")

-- UUIDs: one per device, which finds it too.
local uuid7 = peripheral.getUuid("thing_7")
ok(string.match(uuid7, "^%x+%-%x+%-%x+%-%x+%-%x+$") and #uuid7 == 36, uuid7 .. " is a UUID")
eq(peripheral.getUuid("left"), peripheral.getUuid("thing_left"), "by side")
eq(peripheral.getUuid(uuid7), uuid7, "by UUID")
eq(peripheral.getUuid("thing_8"), nil)
eq(peripheral.isPresent(uuid7), true, "a UUID finds the device")
eq(peripheral.call(string.upper(uuid7), "which"), "hub", "in any case")
eq(peripheral.get(uuid7).id, "thing_7")
eq(peripheral.wrap(uuid7).id, "thing_7")

-- list / get: what the devices are, with their /dev paths.
local function info(id, types, path) return { id = id, uuid = peripheral.getUuid(id), types = types, path = path } end
eq(peripheral.list(), {
    info("hub_top", { "hub" }, "/dev/hub0"),
    info("slots_bottom", { "slots" }, "/dev/slots0"),
    info("thing_7", { "thing" }, "/dev/thing0"),
    info("thing_left", { "thing" }, "/dev/thing1"),
})
eq(peripheral.get("thing_7"), info("thing_7", { "thing" }, "/dev/thing0"))
eq(peripheral.get("left"), info("thing_left", { "thing" }, "/dev/thing1"), "a side gives the device on it")
eq(peripheral.get("thing_8"), nil)
eq(peripheral.get("/dev/thing0").id, "thing_7", "a /dev path")
eq(peripheral.get("/dev/by-uuid/" .. uuid7).id, "thing_7", "a /dev/by-uuid path")
eq(fs.readFileSync("/dev/thing0", "utf8"),
    '{"id":"thing_7","uuid":"' .. uuid7 .. '","types":["thing"]}', "the device file")

-- wrap: the device's methods, called with a colon.
local thing = peripheral.wrap("thing_7")
eq(thing.id, "thing_7")
eq(thing.uuid, uuid7)
eq(thing.type, "thing")
eq(thing.types, { "thing" })
eq(thing:which(), "hub")
eq(thing:name(), "thing_7", "the attachment name is the id")
eq(peripheral.wrap("left").id, "thing_left", "by side, named by id")
eq(peripheral.wrap("/dev/thing1"):which(), "left", "by path")
eq(peripheral.call("/dev/thing0", "name"), "thing_7", "call by path")
eq(peripheral.wrap("nothing"), nil)

-- Positions count from 1 in Lua, through wrap and call alike; JS counts the same slots from 0.
local slots = peripheral.wrap("bottom")
eq(slots:item(1), "item in 0")
eq(slots:lastSlot(), 9)
eq(peripheral.call("slots_bottom", "item", 3), "item in 2")
fs.writeFileSync("/slots.js", [[
const peripheral = require('peripheral');
process.stdout.write(peripheral.call('slots_bottom', 'item', 0) + ',' + peripheral.wrap('bottom').lastSlot());
]])
eq(child_process.execSync("/slots.js"), "item in 0,8", "JS counts from 0")

-- find: every device of a type, wrapped.
eq(ids(peripheral.find("thing")), { "thing_7", "thing_left" })
eq(ids(peripheral.find("thing", function(d) return d:which() == "left" end)), { "thing_left" })
eq(peripheral.find("monitor"), {})
throws(function() peripheral.find(1) end, "ERR_INVALID_ARG_TYPE")
throws(function() peripheral.find("thing", "x") end, "ERR_INVALID_ARG_TYPE")

-- The async module.
local pasync = require("peripheral/async")
eq(pasync.call("thing_7", "which"), "hub")
eq(pasync.call("/dev/thing1", "which"), "left")
eq(pasync.getType("left"), { "thing" })
eq(pasync.getUuid("thing_7"), uuid7)
eq(pasync.call("slots_bottom", "item", 2), "item in 1", "from 1 here too")
eq(ids(pasync.list()), { "hub_top", "slots_bottom", "thing_7", "thing_left" })

-- Attach and detach: events with the device, the lowest free number again.
local seen = {}
peripheral.on("attach", function(d) seen[#seen + 1] = "+" .. d.id .. "=" .. d.path end)
peripheral.on("detach", function(d) seen[#seen + 1] = "-" .. d.id .. "=" .. d.path end)
throws(function() peripheral.on("change", function() end) end, "ERR_INVALID_ARG_VALUE")
peripheral.call("top", "detach7")
timers.setTimeout(50)
eq(peripheral.get("/dev/thing0"), nil, "gone from /dev")
peripheral.call("top", "attach9")
timers.setTimeout(50)
eq(seen, { "-thing_7=/dev/thing0", "+thing_9=/dev/thing0" }, "the freed number is reused")
eq(peripheral.get("/dev/thing0").id, "thing_9")
