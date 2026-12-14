-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The client side of the service manager (internal/services.ts), shared by `service` and `service/async`: requests
--- to the root process as kernel messages (`{ service = { id, op, name } }`, answered with
--- `{ serviceReply = id, ok, value | error }`), waited for by blocking the process or in a task.

local kernel = require("internal/kernel")
local bus = require("internal/events")
local loop = require("internal/loop")
local async = require("internal/async")
local errors = require("internal/errors")


local nextRequest = 1
--- Replies that arrived before anyone waited for them, and the requests of tasks waiting for one.
local replies, waiting = {}, {}
local listening = false

local function route(message)
    local reply = message and message.data
    if message == nil or message.from ~= 0 or type(reply) ~= "table" or type(reply.serviceReply) ~= "number" then
        return
    end
    local callback = waiting[reply.serviceReply]
    if callback == nil then
        replies[reply.serviceReply] = reply
        return
    end
    waiting[reply.serviceReply] = nil
    callback(reply)
end

local function replyValue(reply, level)
    if reply.ok then return reply.value end
    local err = reply.error or {}
    errors.raise(errors.new("Error", err.code, err.message or "The service manager failed", level + 1))
end

local function noManager(op, level)
    errors.raise(errors.new("Error", "ENOTSUP",
        "service." .. op .. "(): the service manager runs in the root process, not in this one", level + 1))
end

local function request(op, name)
    local id = nextRequest
    nextRequest = nextRequest + 1
    kernel.send(0, { service = { id = id, op = op, name = name } })
    return id
end

--- Ask the manager and wait for its answer (blocking the process).
local function invoke(op, name)
    if kernel.pid() == 0 then noManager(op, 3) end
    local id = request(op, name)
    while replies[id] == nil do route(kernel.receive()) end
    local reply = replies[id]
    replies[id] = nil
    return replyValue(reply, 3)
end

--- Ask the manager and wait for its answer in the calling task (the process's other tasks run meanwhile).
local function invokeAsync(op, name)
    if kernel.pid() == 0 then noManager(op, 3) end
    if not listening then
        listening = true
        bus.on("cc:message", function()
            local message = kernel.tryReceive()
            while message ~= nil do
                route(message)
                message = kernel.tryReceive()
            end
        end)
    end
    local reply = async.await(1, function(callback)
        -- The process waits for the answer, as for any pending operation.
        local handle = loop.handle()
        local id = request(op, name)
        waiting[id] = function(answer)
            loop.handleClose(handle)
            callback(answer)
        end
    end)
    return replyValue(reply, 3)
end

return { invoke = invoke, invokeAsync = invokeAsync }
