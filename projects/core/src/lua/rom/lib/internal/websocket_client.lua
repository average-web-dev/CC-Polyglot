-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The WebSocket client of `websocket` and `websocket/async` (20.L L6e), after lua-websockets and lua-http's
--- websocket: `connect` gives an object with `send`, `receive` and `close`, no events (L6 Q7). The connection keeps the
--- messages it receives (the native `queue` option), so none is lost while the program is not receiving. The blocking
--- flavour waits in the native calls; the async one waits for the connection's events in the calling task. An open
--- connection keeps the program alive until it is closed, as in JS.

local bus = require("internal/events")
local loop = require("internal/loop")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local timers = require("internal/timer")

local M = {}

local ABNORMAL_CLOSURE = 1006

local function native()
    local ok, http = pcall(require, "internal/http")
    if ok then return http end
    return nil, errors.new("Error", "ERR_HTTP_DISABLED", "HTTP is turned off on this server", 4)
end

local function closedError(status, level)
    local reason = status and status.reason or "Connection closed"
    return errors.new("Error", "ERR_WEBSOCKET_CLOSED", reason, level,
        { closeCode = status and status.code, reason = status and status.reason })
end

local function timedOut(level)
    return errors.new("Error", "ETIMEDOUT", "Timed out", level)
end

local function optionsOf(url, options)
    validators.validateString(url, "url")
    if options == nil then options = {} end
    validators.validateTable(options, "options")
    if options.timeout ~= nil then validators.validateNumber(options.timeout, "options.timeout") end
    local headers
    if options.headers ~= nil then
        validators.validateTable(options.headers, "options.headers")
        headers = {}
        for name, value in pairs(options.headers) do
            validators.validateString(name, "options.headers key")
            validators.validateString(value, "options.headers." .. name)
            headers[name] = value
        end
    end
    return { url = url, headers = headers, timeout = options.timeout, queue = true }
end

--- The headers as LuaSocket gives them (lower-case name → the values joined with ", "), and every header on its own
--- as lua-http's `headers:each()` does (`{ name, value }` in the order received), for one sent several times
--- (Set-Cookie).
local function headersOf(handle)
    local headers, raw = {}, {}
    for _, pair in ipairs(handle:getResponseHeaders()) do
        local name = string.lower(pair[1])
        local existing = headers[name]
        headers[name] = existing == nil and pair[2] or existing .. ", " .. pair[2]
        raw[#raw + 1] = { name, pair[2] }
    end
    return headers, raw
end

local function messageOf(result)
    return result.message, result.binary and "binary" or "text"
end

local WebSocket = {}
WebSocket.__index = WebSocket
WebSocket.__name = "WebSocketConnection"

local function wrap(handle, url, isAsync)
    local headers, rawheaders = headersOf(handle)
    local ws = setmetatable({
        url = url, headers = headers, rawheaders = rawheaders, _handle = handle, _async = isAsync,
        _keepAlive = loop.handle(),
    }, WebSocket)
    local onClosed
    onClosed = function(id)
        if id ~= handle.id then return end
        bus.off("websocket_closed", onClosed)
        if ws._keepAlive ~= nil then
            loop.handleClose(ws._keepAlive)
            ws._keepAlive = nil
        end
    end
    bus.on("websocket_closed", onClosed)
    return ws
end

--- Send a message: `opcode` `"text"` (the default; the bytes must be UTF-8) or `"binary"`. True, or nil and an error
--- once the connection is closed.
function WebSocket:send(message, opcode)
    validators.validateString(message, "message")
    if opcode ~= nil then validators.validateOneOf(opcode, "opcode", { "text", "binary" }) end
    local ok, err = pcall(self._handle.send, self._handle, message, opcode == "binary")
    if not ok then
        if self._handle:getCloseStatus() ~= nil or tostring(err):find("closed", 1, true) then
            return nil, closedError(self._handle:getCloseStatus(), 2)
        end
        errors.raise(err)
    end
    return true
end

local function receiveBlocking(self, timeout)
    local ok, result = pcall(self._handle.receive, self._handle, timeout)
    if not ok then return nil, closedError(self._handle:getCloseStatus(), 3) end
    if result.success then return messageOf(result) end
    if result.reason == "Timed out" then return nil, timedOut(3) end
    return nil, closedError(self._handle:getCloseStatus() or { reason = result.reason }, 3)
end

local function receiveAsync(self, timeout)
    local handle = self._handle
    while true do
        local queued = handle:tryReceive()
        if queued ~= nil then return messageOf(queued) end
        local status = handle:getCloseStatus()
        if status ~= nil then return nil, closedError(status, 3) end
        local why = async.await(1, function(callback)
            local timer, onMessage, onClosed
            local function stop(reason)
                bus.off("websocket_message", onMessage)
                bus.off("websocket_closed", onClosed)
                if timer ~= nil then timer:cancel() end
                callback(reason)
            end
            onMessage = function(id) if id == handle.id then stop("message") end end
            onClosed = function(id) if id == handle.id then stop("closed") end end
            -- Listening first, then looking again: a message between the two looks is not missed.
            bus.on("websocket_message", onMessage)
            bus.on("websocket_closed", onClosed)
            if handle:tryReceive() ~= nil or handle:getCloseStatus() ~= nil then
                stop("again")
                return
            end
            if timeout ~= nil then timer = timers.after(timeout * 1000, function() stop("timeout") end) end
            return {
                close = function()
                    bus.off("websocket_message", onMessage)
                    bus.off("websocket_closed", onClosed)
                    if timer ~= nil then timer:cancel() end
                end,
            }
        end)
        if why == "timeout" then return nil, timedOut(3) end
    end
end

--- The next message and its opcode (`"text"` or `"binary"`), waiting at most `timeout` seconds. Nil and an error once
--- the connection is closed (`ERR_WEBSOCKET_CLOSED`, with the `closeCode` and `reason`) or on a timeout (`ETIMEDOUT`).
function WebSocket:receive(timeout)
    if timeout ~= nil then validators.validateNumber(timeout, "timeout") end
    if self._async then return receiveAsync(self, timeout) end
    return receiveBlocking(self, timeout)
end

--- Close the connection with the closing handshake and wait for the server's answer (messages still arriving are
--- dropped): whether it closed cleanly, the close code and the reason.
function WebSocket:close(code, reason)
    if code ~= nil then validators.validateInteger(code, "code") end
    if reason ~= nil then validators.validateString(reason, "reason") end
    local handle = self._handle
    if handle:getCloseStatus() == nil then
        local ok, err = pcall(handle.close, handle, code, reason)
        if not ok and handle:getCloseStatus() == nil then errors.raise(err) end
        while handle:getCloseStatus() == nil do
            local message, failure = self:receive()
            if message == nil and failure.code ~= "ETIMEDOUT" and handle:getCloseStatus() == nil then break end
        end
    end
    local status = handle:getCloseStatus() or {}
    local closeCode = status.code
    return closeCode ~= nil and closeCode ~= ABNORMAL_CLOSURE, closeCode, status.reason
end

local function connect(url, options, isAsync)
    local request = optionsOf(url, options)
    local http, err = native()
    if http == nil then return nil, err end

    local handle, reason, failure
    if isAsync then
        handle, reason = async.await(1, function(callback)
            local pending, keepAlive, onSuccess, onFailure
            local function stop()
                bus.off("websocket_success", onSuccess)
                bus.off("websocket_failure", onFailure)
                if keepAlive ~= nil then
                    loop.handleClose(keepAlive)
                    keepAlive = nil
                end
            end
            onSuccess = function(id, _, websocket)
                if pending == nil or id ~= pending.id then return end
                stop()
                callback(websocket, nil)
            end
            onFailure = function(id, _, why)
                if pending == nil or id ~= pending.id then return end
                stop()
                callback(nil, why)
            end
            -- Listening first: the connection's event cannot arrive before it is listened for.
            bus.on("websocket_success", onSuccess)
            bus.on("websocket_failure", onFailure)
            local ok, result = pcall(http.websocket, request)
            if not ok then
                stop()
                failure = result
                callback(nil, nil)
                return
            end
            pending = result
            keepAlive = loop.handle()
            return {
                close = function()
                    stop()
                    pending:close()
                end,
            }
        end)
    else
        local ok, pending = pcall(http.websocket, request)
        if not ok then return nil, pending end
        local outcome = pending:await()
        handle, reason = outcome.websocket, outcome.error
    end
    if failure ~= nil then return nil, failure end
    if handle == nil then return nil, errors.new("Error", "ERR_WEBSOCKET_CONNECT", reason or "Connection failed", 3) end
    return wrap(handle, url, isAsync)
end

function M.connect(url, options) return connect(url, options, false) end
function M.connectAsync(url, options) return connect(url, options, true) end

return M
