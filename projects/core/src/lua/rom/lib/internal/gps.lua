-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The satellite-less GPS (internal/gps.ts in Lua, the same messages and arithmetic), in CC: Tweaked's wire format:
--- a client sends "PING" on CHANNEL_GPS (reply channel CHANNEL_GPS), every host answers on the reply channel with its
--- position `{ x, y, z }`; the client measures how far away each answer came from (the distance its modem reports) and
--- calculates where it is. No repeater passes GPS on. Four hosts that do not lie in a plane give an exact fix (three if the client is not mirrored by
--- their plane).

local config = require("config")
local system = require("system")
local peripheral = require("peripheral")
local loop = require("internal/loop")
local net = require("internal/net")
local async = require("internal/async")
local geometry = require("geometry")
local timers = require("internal/timer")

local M = {}

--- The channel of GPS requests and answers.
M.CHANNEL_GPS = 65534
local PING = "PING"

M.cfg = config.define("gps", {
    timeout = {
        type = "number", default = 2, min = 0,
        description = "Seconds `locate` (gps/promises) waits for hosts to answer.",
    },
    position = {
        type = "array", items = "number", default = {},
        description = "The coordinates [x, y, z] of this computer's modem, answered by the gps-host service (empty: none).",
        validate = function(list)
            if #list == 0 then return nil end
            if #list ~= 3 then return "must be empty or [x, y, z]" end
            for _, n in ipairs(list) do
                if n ~= n or n == math.huge or n == -math.huge then return "must be empty or [x, y, z]" end
            end
            return nil
        end,
    },
})

local function sub(a, b) return { a[1] - b[1], a[2] - b[2], a[3] - b[3] } end
local function add(a, b) return { a[1] + b[1], a[2] + b[2], a[3] + b[3] } end
local function mul(a, k) return { a[1] * k, a[2] * k, a[3] * k } end
local function dot(a, b) return a[1] * b[1] + a[2] * b[2] + a[3] * b[3] end
local function cross(a, b) return { a[2] * b[3] - a[3] * b[2], a[3] * b[1] - a[1] * b[3], a[1] * b[2] - a[2] * b[1] } end
local function length(a) return math.sqrt(dot(a, a)) end
local function normalize(a) return mul(a, 1 / length(a)) end
--- Math.round of JS: halves round up.
local function roundHalf(n) return math.floor(n + 0.5) end
local function round(a)
    local out = {}
    for i = 1, 3 do out[i] = roundHalf(a[i] * 100) / 100 + 0 end
    return out
end
local function same(a, b) return a[1] == b[1] and a[2] == b[2] and a[3] == b[3] end

--- The points at distance `d` from each of three fixes `{ p = {x, y, z}, d }`: none (collinear hosts), one, or two
--- (mirrored by their plane).
function M.trilaterate(a, b, c)
    local a2b = sub(b.p, a.p)
    local a2c = sub(c.p, a.p)
    if length(a2b) == 0 or length(a2c) == 0 or math.abs(dot(normalize(a2b), normalize(a2c))) > 0.999 then return {} end
    local d = length(a2b)
    local ex = normalize(a2b)
    local i = dot(ex, a2c)
    local ey = normalize(sub(a2c, mul(ex, i)))
    local j = dot(ey, a2c)
    local ez = cross(ex, ey)
    local x = (a.d * a.d - b.d * b.d + d * d) / (2 * d)
    local y = (a.d * a.d - c.d * c.d - x * x + (x - i) * (x - i) + j * j) / (2 * j)
    local base = add(a.p, add(mul(ex, x), mul(ey, y)))
    local zSquared = a.d * a.d - x * x - y * y
    if zSquared > 0 then
        local z = math.sqrt(zSquared)
        local up = round(add(base, mul(ez, z)))
        local down = round(sub(base, mul(ez, z)))
        if same(up, down) then return { up } end
        return { up, down }
    end
    return { round(base) }
end

--- Of two candidates, the one that fits `fix` better (both if neither does).
local function narrow(candidates, fix)
    if #candidates < 2 then return candidates end
    local function err(p) return math.abs(length(sub(p, fix.p)) - fix.d) end
    local e1, e2 = err(candidates[1]), err(candidates[2])
    if math.abs(e1 - e2) < 0.01 then return candidates end
    return { e1 < e2 and candidates[1] or candidates[2] }
end

local DISTANCE_TOLERANCE = 0.05

--- The position from the fixes so far: the candidates, nil while more are needed, or "inconsistent" when no point has
--- the distances measured.
function M.solve(fixes)
    local candidates = {}
    for a = 1, #fixes do
        for b = a + 1, #fixes do
            for c = b + 1, #fixes do
                if #candidates == 0 then candidates = M.trilaterate(fixes[a], fixes[b], fixes[c]) end
            end
        end
    end
    if #candidates == 0 then return nil end
    for _, fix in ipairs(fixes) do candidates = narrow(candidates, fix) end
    local fitting = {}
    for _, p in ipairs(candidates) do
        local fits = true
        for _, fix in ipairs(fixes) do
            if math.abs(length(sub(p, fix.p)) - fix.d) > DISTANCE_TOLERANCE then fits = false end
        end
        if fits then fitting[#fitting + 1] = p end
    end
    if #fitting == 0 then return "inconsistent" end
    return fitting
end

--- Open CHANNEL_GPS where it is closed; the modems that had it closed (to close it again afterwards).
local function openGps()
    local opened = {}
    for _, id in ipairs(net.modems()) do
        -- No free channel, or the modem went away: it cannot hear answers.
        pcall(function()
            if not peripheral.call(id, "isOpen", M.CHANNEL_GPS) then
                peripheral.call(id, "open", M.CHANNEL_GPS)
                opened[#opened + 1] = id
            end
        end)
    end
    return opened
end

--- A host's answer: a list of three finite numbers.
local function positionOf(msg)
    if type(msg) ~= "table" or #msg ~= 3 then return nil end
    for i = 1, 3 do
        local n = msg[i]
        if type(n) ~= "number" or n ~= n or n == math.huge or n == -math.huge then return nil end
    end
    return { msg[1], msg[2], msg[3] }
end

--- Ask the hosts around for a position (waits in the calling task): `{ point = { x, y, z } | nil, reason?, hosts }`.
function M.locate(timeout)
    local seconds = timeout
    if seconds == nil then seconds = M.cfg:get("timeout") end
    return async.await(1, function(settle)
        local fixes, timer, finished, opened = {}, nil, false, {}
        local onModem
        local function finish()
            if finished then return end
            finished = true
            if timer ~= nil then timer:cancel() end
            system.off("modem_message", onModem)
            for _, id in ipairs(opened) do pcall(peripheral.call, id, "close", M.CHANNEL_GPS) end
            local candidates = M.solve(fixes)
            if candidates == nil then
                settle({ point = nil, reason = #fixes < 3 and "no-answer" or "collinear", hosts = #fixes })
            elseif candidates == "inconsistent" then
                settle({ point = nil, reason = "inconsistent", hosts = #fixes })
            elseif #candidates > 1 then
                settle({ point = nil, reason = "ambiguous", hosts = #fixes })
            else
                local p = candidates[1]
                settle({ point = geometry.point(p[1], p[2], p[3]), hosts = #fixes })
            end
        end
        function onModem(side, channel, reply, msg, distance)
            if channel ~= M.CHANNEL_GPS or reply ~= M.CHANNEL_GPS or not net.isOwn(side) then return end
            local d, p = net.distanceOf(side, distance), positionOf(msg)
            if d == nil or p == nil then return end
            for _, fix in ipairs(fixes) do if same(fix.p, p) then return end end
            fixes[#fixes + 1] = { p = p, d = d }
            local candidates = M.solve(fixes)
            if type(candidates) == "table" and #candidates == 1 then finish() end
        end
        system.on("modem_message", onModem)
        opened = openGps()
        if #net.transmitRaw(M.CHANNEL_GPS, M.CHANNEL_GPS, PING) == 0 then return finish() end
        timer = timers.after(seconds * 1000, finish)
    end)
end

--- Answer position requests as a host at `position` ({ x, y, z } as a list; keeps the process alive); returns the
--- function that stops it.
function M.serve(position)
    local answer = { position[1], position[2], position[3] }
    local function onModem(side, channel, reply, msg, distance)
        -- As CC's host: only requests whose distance is known (a wireless modem), answered on the modem they came by.
        if channel ~= M.CHANNEL_GPS or msg ~= PING or not net.isOwn(side) or net.distanceOf(side, distance) == nil then
            return
        end
        pcall(peripheral.call, side, "transmit", reply, M.CHANNEL_GPS, answer)
    end
    system.on("modem_message", onModem)
    net.openChannel(M.CHANNEL_GPS)
    local stopKeeping = net.keepOpen(M.CHANNEL_GPS)
    local handle = loop.handle()
    return function()
        system.off("modem_message", onModem)
        stopKeeping()
        loop.handleClose(handle)
    end
end

return M
