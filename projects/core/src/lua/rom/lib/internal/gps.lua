-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The satellite-less GPS (internal/gps.ts in Lua, the same messages and arithmetic): hosts with a known position
--- answer a broadcast on GPS_PORT (`{ gps = "locate" }` → `{ gps = "position", x, y, z }`); the client measures how
--- far away each answer came from (the distance its modem reports) and calculates where it is. GPS datagrams never pass
--- a repeater (ttl 0). Four hosts that do not lie in a plane give an exact fix (three if the client is not mirrored by
--- their plane).

local config = require("config")
local dgram = require("internal/dgram_socket")
local async = require("internal/async")
local geometry = require("geometry")
local timers = require("internal/timer")

local M = {}

M.GPS_PORT = 65534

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

--- Ask the hosts around for a position (waits in the calling task): `{ point = { x, y, z } | nil, reason?, hosts }`.
function M.locate(timeout)
    local seconds = timeout
    if seconds == nil then seconds = M.cfg:get("timeout") end
    return async.await(1, function(settle)
        local socket = dgram.createSocket("udp4")
        local fixes, timer, finished = {}, nil, false
        local function finish()
            if finished then return end
            finished = true
            if timer ~= nil then timer:cancel() end
            socket:close()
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
        socket:on("error", finish)
        socket:on("message", function(msg, rinfo)
            if type(msg) ~= "table" or msg.gps ~= "position" or rinfo.distance == nil then return end
            local p = { msg.x, msg.y, msg.z }
            for i = 1, 3 do
                local n = p[i]
                if type(n) ~= "number" or n ~= n or n == math.huge or n == -math.huge then return end
            end
            for _, fix in ipairs(fixes) do if same(fix.p, p) then return end end
            fixes[#fixes + 1] = { p = p, d = rinfo.distance }
            local candidates = M.solve(fixes)
            if type(candidates) == "table" and #candidates == 1 then finish() end
        end)
        socket:setTTL(0)
        socket:setBroadcast(true)
        socket:bind(0, function()
            socket:send({ gps = "locate" }, M.GPS_PORT, dgram.BROADCAST, function(err)
                if err ~= nil then finish() end
            end)
        end)
        timer = timers.after(seconds * 1000, finish)
    end)
end

--- Answer position requests as a host at `position` ({ x, y, z } as a list); returns the function that stops it.
function M.serve(position)
    local socket = dgram.createSocket("udp4")
    socket:on("error", function() --[[ an answer nobody can receive ]] end)
    socket:on("message", function(msg, rinfo)
        if type(msg) ~= "table" or msg.gps ~= "locate" then return end
        socket:send({ gps = "position", x = position[1], y = position[2], z = position[3] }, rinfo.port, rinfo.address,
            function() end)
    end)
    socket:setTTL(0)
    socket:bind(M.GPS_PORT)
    return function() socket:close() end
end

return M
