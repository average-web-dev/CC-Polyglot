-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The HTTP client of `http` and `http/async` (20.L L6d): the request's options, the native request (internal/http)
--- and its response as LuaSocket gives it (body, status, headers, status text) or as a stream object. `request`
--- blocks the process in the native wait; `requestAsync` waits for the request's event in the calling task and aborts
--- the request when the task is closed.

local bus = require("internal/events")
local loop = require("internal/loop")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local mimeTypes = require("internal/url")

local M = {}

local function native()
    local ok, http = pcall(require, "internal/http")
    if ok then return http end
    return nil, errors.new("Error", "ERR_HTTP_DISABLED", "HTTP is turned off on this server", 4)
end

--- The native request's options from a URL or an options table, and whether the response is a stream.
local function optionsOf(request)
    if type(request) == "string" then request = { url = request } end
    validators.validateTable(request, "request")
    validators.validateString(request.url, "request.url")
    if request.method ~= nil then validators.validateString(request.method, "request.method") end
    if request.body ~= nil then validators.validateString(request.body, "request.body") end
    if request.timeout ~= nil then validators.validateNumber(request.timeout, "request.timeout") end
    if request.redirect ~= nil then validators.validateBoolean(request.redirect, "request.redirect") end
    if request.stream ~= nil then validators.validateBoolean(request.stream, "request.stream") end
    local headers
    if request.headers ~= nil then
        validators.validateTable(request.headers, "request.headers")
        headers = {}
        for name, value in pairs(request.headers) do
            validators.validateString(name, "request.headers key")
            if type(value) ~= "string" and type(value) ~= "number" then
                errors.raise(errors.invalidArgType("request.headers." .. name, { "string", "number" }, value, 4))
            end
            headers[name] = tostring(value)
        end
    end
    return {
        url = request.url, method = request.method, body = request.body, headers = headers, binary = true,
        redirect = request.redirect, timeout = request.timeout,
    }, request.stream == true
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

-- A response read as a stream: io-file-like reads over the native response.
local Response = {}
Response.__index = Response
Response.__name = "HttpResponse"

--- Read as `file:read` does: a count of bytes, `"l"` (a line without its end), `"L"` (with it) or `"a"` (the rest);
--- nil at the end (`"a"` gives `""`).
function Response:read(format)
    if format == nil then format = "l" end
    if type(format) == "string" then format = string.gsub(format, "^%*", "") end
    if self._closed then errors.raise(errors.new("Error", "ERR_STREAM_CLOSED", "The response is closed", 2)) end
    if type(format) == "number" then
        validators.validateInteger(format, "format", 0)
        if format == 0 then return "" end
        return self._handle:read(format)
    elseif format == "l" or format == "L" then
        return self._handle:readLine(format == "L")
    elseif format == "a" then
        return self._handle:readAll() or ""
    end
    errors.raise(errors.invalidArgValue("format", format, "must be a count, 'l', 'L' or 'a'", 2))
end

--- An iterator over the lines of the rest of the body, as `file:lines` (without their ends).
function Response:lines()
    return function() return self:read("l") end
end

--- Close the response; reading afterwards raises.
function Response:close()
    if self._closed then return end
    self._closed = true
    self._handle:close()
end

local function settle(response, reason, stream)
    if response == nil then return nil, errors.new("Error", "ERR_HTTP_REQUEST", reason or "Request failed", 4) end
    local status = response:getResponseCode()
    local headers, rawheaders = headersOf(response)
    if stream then
        return setmetatable({
            status = status.code, statusText = status.message, headers = headers, rawheaders = rawheaders,
            _handle = response, _closed = false,
        }, Response)
    end
    local body = response:readAll() or ""
    response:close()
    return body, status.code, headers, status.message, rawheaders
end

function M.request(request)
    local options, stream = optionsOf(request)
    local http, err = native()
    if http == nil then return nil, err end
    local ok, handle = pcall(http.request, options)
    if not ok then return nil, handle end
    local outcome = handle:await()
    return settle(outcome.response, outcome.error, stream)
end

function M.requestAsync(request)
    local options, stream = optionsOf(request)
    local http, err = native()
    if http == nil then return nil, err end
    local failure
    local response, reason = async.await(1, function(callback)
        local handle, keepAlive, done, onSuccess, onFailure
        local function stop()
            done = true
            bus.off("http_success", onSuccess)
            bus.off("http_failure", onFailure)
            if keepAlive ~= nil then loop.handleClose(keepAlive) end
        end
        -- Listening first: the request's event cannot arrive before it is listened for.
        onSuccess = function(id, _, result)
            if done or handle == nil or id ~= handle.id then return end
            stop()
            callback(result, nil)
        end
        onFailure = function(id, _, why, result)
            if done or handle == nil or id ~= handle.id then return end
            stop()
            callback(result, why)
        end
        bus.on("http_success", onSuccess)
        bus.on("http_failure", onFailure)
        local ok, result = pcall(http.request, options)
        if not ok then
            stop()
            failure = result
            callback(nil, nil)
            return
        end
        handle = result
        keepAlive = loop.handle()
        return {
            close = function()
                if done then return end
                stop()
                handle:abort()
            end,
        }
    end)
    if failure ~= nil then return nil, failure end
    return settle(response, reason, stream)
end

--- A `Content-Type` (or any MIME type): its type and subtype (lower case) and its parameters as a table, or nil and
--- an error (`ERR_INVALID_MIME_SYNTAX`).
function M.parseContentType(value)
    validators.validateString(value, "value")
    local ok, parsed = pcall(mimeTypes.parseMimeType, value)
    if not ok then return nil, parsed end
    local params = {}
    for _, pair in ipairs(parsed.params) do params[pair.name] = pair.value end
    return parsed.type, parsed.subtype, params
end

return M
