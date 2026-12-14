-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `url`: URLs as tables and back (20.L L6c, after LuaSocket's socket.url), Lua's form of JS's URL and
--- URLSearchParams. Parsing, building and query text are the WHATWG URL Standard's, Java's (internal/url), so a URL
--- reads the same in every language.

local native = require("internal/url")
local errors = require("internal/errors")
local validators = require("internal/validators")

local url = {}

local function invalid(input, base)
    return errors.new("TypeError", "ERR_INVALID_URL", "Invalid URL", 3, { input = input, base = base })
end

local function nonEmpty(text)
    if text == "" then return nil end
    return text
end

local function toTable(parts)
    return {
        href = parts.href,
        scheme = string.sub(parts.protocol, 1, -2),
        user = nonEmpty(parts.username),
        password = nonEmpty(parts.password),
        host = nonEmpty(parts.hostname),
        port = tonumber(parts.port),
        path = parts.pathname,
        query = parts.query,
        fragment = parts.fragment,
        origin = parts.origin,
    }
end

--- A URL's parts, resolved against `base` if given, or nil and an error (`ERR_INVALID_URL`).
function url.parse(text, base)
    validators.validateString(text, "url")
    if base ~= nil then validators.validateString(base, "base") end
    local parts = native.parse(text, base)
    if parts == nil then return nil, invalid(text, base) end
    return toTable(parts)
end

--- A URL from its parts (`scheme` and the others `parse` gives; `href` and `origin` are ignored), with the
--- characters each part may not hold percent-encoded, or nil and an error (`ERR_INVALID_URL`).
function url.build(parts)
    validators.validateTable(parts, "parts")
    validators.validateString(parts.scheme, "parts.scheme")
    for _, key in ipairs({ "user", "password", "host", "path", "query", "fragment" }) do
        if parts[key] ~= nil then validators.validateString(parts[key], "parts." .. key) end
    end
    if parts.port ~= nil then validators.validateInteger(parts.port, "parts.port", 0, 65535) end

    local start
    if parts.host ~= nil then
        start = parts.scheme .. "://" .. parts.host
    else
        start = parts.scheme .. ":" .. (parts.path or "")
    end
    local parsed = native.parse(start)
    if parsed == nil then return nil, invalid(start) end

    local href = parsed.href
    local function set(component, value)
        if value ~= nil then href = native.set(href, component, value).href end
    end
    set("username", parts.user)
    set("password", parts.password)
    if parts.port ~= nil then set("port", tostring(parts.port)) end
    if parts.host ~= nil then set("pathname", parts.path) end
    if parts.query ~= nil then set("search", "?" .. parts.query) end
    if parts.fragment ~= nil then set("hash", "#" .. parts.fragment) end
    return href
end

--- `relative` resolved against `base` (both URLs as text), or nil and an error (`ERR_INVALID_URL`).
function url.absolute(base, relative)
    validators.validateString(base, "base")
    validators.validateString(relative, "relative")
    local parts = native.parse(relative, base)
    if parts == nil then return nil, invalid(relative, base) end
    return parts.href
end

--- Every byte but letters, digits and `-_.!~*'()` as `%XX` (as JS's encodeURIComponent).
function url.escape(text)
    validators.validateString(text, "text")
    return (string.gsub(text, "[^%w%-_%.!~%*'%(%)]", function(c) return string.format("%%%02X", string.byte(c)) end))
end

--- `%XX` sequences decoded into their bytes; the rest stays.
function url.unescape(text)
    validators.validateString(text, "text")
    return (string.gsub(text, "%%(%x%x)", function(h) return string.char(tonumber(h, 16)) end))
end

--- Query text (`a=1&b=2`, a leading `?` skipped; `+` is a space) as a table of names and values: a name given more
--- than once has the list of its values, in order.
function url.parseQuery(text)
    validators.validateString(text, "text")
    if string.sub(text, 1, 1) == "?" then text = string.sub(text, 2) end
    local result = {}
    for _, pair in ipairs(native.parseForm(text)) do
        local existing = result[pair.name]
        if existing == nil then
            result[pair.name] = pair.value
        elseif type(existing) == "table" then
            existing[#existing + 1] = pair.value
        else
            result[pair.name] = { existing, pair.value }
        end
    end
    return result
end

local function scalar(value, name)
    local kind = type(value)
    if kind == "string" then return value end
    if kind == "number" or kind == "boolean" then return tostring(value) end
    errors.raise(errors.invalidArgType(name, { "string", "number", "boolean" }, value, 3))
end

--- Query text from a table of names and values (a list as the value repeats the name), the names sorted.
function url.buildQuery(params)
    validators.validateTable(params, "params")
    local names = {}
    for name in pairs(params) do
        if type(name) ~= "string" then
            errors.raise(errors.invalidArgType("params key", "string", name, 2))
        end
        names[#names + 1] = name
    end
    table.sort(names)
    local out = {}
    for _, name in ipairs(names) do
        local value = params[name]
        local key = native.formEncode(name)
        if type(value) == "table" then
            for i, item in ipairs(value) do
                out[#out + 1] = key .. "=" .. native.formEncode(scalar(item, "params." .. name .. "[" .. i .. "]"))
            end
        else
            out[#out + 1] = key .. "=" .. native.formEncode(scalar(value, "params." .. name))
        end
    end
    return table.concat(out, "&")
end

return url
