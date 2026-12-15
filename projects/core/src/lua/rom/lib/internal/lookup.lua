-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The hostname lookup behind `dns` and `dns/async` (internal/lookup.ts in Lua): a computer id, `localhost` and the
--- own hostname, /etc/hosts, else a broadcast query on port 53 that the computer with the name answers (JS's OS
--- answers for every computer). Waits in the calling task.

local dgram = require("internal/dgram_socket")
local net = require("internal/net")
local hostname = require("internal/hostname")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local timers = require("internal/timer")

local M = {}

local function lookupError(name)
    return errors.new("Error", "ENOTFOUND", "getaddrinfo ENOTFOUND " .. name, 4,
        { syscall = "getaddrinfo", hostname = name })
end

--- The answer without the network: an id, `localhost`, our own hostname or an /etc/hosts entry.
local function localId(name)
    if string.find(name, "^%d+$") then return tonumber(name) end
    local key = string.lower(name)
    if key == "localhost" or key == string.lower(hostname.hostname()) then return net.computerId() end
    return hostname.hosts()[key]
end

local function contains(list, value)
    for _, item in ipairs(list) do if item == value then return true end end
    return false
end

local function ask(name, all, seconds)
    return async.await(1, function(settle)
        local socket = dgram.createSocket("udp4")
        local key = string.lower(name)
        local found, timer, settled = {}, nil, false
        local function finish(err)
            if settled then return end
            settled = true
            if timer ~= nil then timer:cancel() end
            socket:close()
            if err ~= nil then settle(nil, err)
            elseif #found > 0 then settle(found)
            else settle(nil, lookupError(name)) end
        end
        socket:on("error", finish)
        socket:on("message", function(msg, rinfo)
            if type(msg) ~= "table" or msg.dns ~= net.DnsMessage.ANSWER or msg.name ~= key then return end
            local id = tonumber(rinfo.address)
            if not contains(found, id) then found[#found + 1] = id end
            if not all then finish() end
        end)
        socket:bind(0, function()
            socket:setBroadcast(true)
            socket:send({ dns = net.DnsMessage.QUERY, name = key }, net.DNS_PORT, dgram.BROADCAST, function(err)
                if err == nil then return end
                -- Without a modem nobody can answer.
                finish(err.code == "ENETUNREACH" and lookupError(name) or err)
            end)
        end)
        timer = timers.after(seconds * 1000, function() finish() end)
    end)
end

--- The ids of the computers that have the hostname `name` (the first answer only, unless `options.all`), or nil and the
--- error (ENOTFOUND, or the socket's).
function M.resolve(name, options)
    validators.validateString(name, "hostname")
    options = M.normalize(options)
    local seconds = options.timeout
    if seconds == nil then seconds = net.cfg:get("timeout") end
    validators.validateNumber(seconds, "options.timeout")
    if seconds < 0 then errors.raise(errors.outOfRange("options.timeout", ">= 0", seconds, 2)) end
    local id = localId(name)
    if id ~= nil then return { id } end
    return ask(name, options.all == true, seconds)
end

function M.normalize(options)
    if options == nil then return {} end
    if type(options) ~= "table" then errors.raise(errors.invalidArgType("options", "table", options, 3)) end
    return options
end

--- `dns.toip`: the first id and `{ name, ids }`, or nil and the error.
function M.toip(name, options)
    local ids, err = M.resolve(name, options)
    if ids == nil then return nil, err end
    return ids[1], { name = name, ids = ids }
end

return M
