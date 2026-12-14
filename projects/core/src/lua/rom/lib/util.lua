-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `util` in Lua: the subset of Node's util that means something for Lua (Q21 of 20.L). format / inspect print values
--- in Lua's syntax (internal/inspect); JS-only parts (promisify, inherits, types, the web classes) are left out.
--- `deepcopy` is Lua's form of JS's structuredClone (after vim.deepcopy).

local inspect = require("internal/inspect")
local errors = require("internal/errors")
local validators = require("internal/validators")
local parseArgs = require("internal/parse_args")

local util = {}

util.format = inspect.format
util.formatWithOptions = inspect.formatWithOptions
util.inspect = inspect.inspect
util.stripVTControlCharacters = inspect.stripVTControlCharacters
util.parseArgs = parseArgs.parseArgs
util.defineCommand = require("internal/define_command").defineCommand
util.deepcopy = require("internal/clone").deepcopy

--- ANSI codes per styleText format: { open, close }.
local STYLES = {
    reset = { 0, 0 }, bold = { 1, 22 }, dim = { 2, 22 }, italic = { 3, 23 }, underline = { 4, 24 },
    blink = { 5, 25 }, inverse = { 7, 27 }, hidden = { 8, 28 }, strikethrough = { 9, 29 },
    black = { 30, 39 }, red = { 31, 39 }, green = { 32, 39 }, yellow = { 33, 39 }, blue = { 34, 39 },
    magenta = { 35, 39 }, cyan = { 36, 39 }, white = { 37, 39 }, gray = { 90, 39 }, grey = { 90, 39 },
    blackBright = { 90, 39 }, redBright = { 91, 39 }, greenBright = { 92, 39 }, yellowBright = { 93, 39 },
    blueBright = { 94, 39 }, magentaBright = { 95, 39 }, cyanBright = { 96, 39 }, whiteBright = { 97, 39 },
    bgBlack = { 40, 49 }, bgRed = { 41, 49 }, bgGreen = { 42, 49 }, bgYellow = { 43, 49 }, bgBlue = { 44, 49 },
    bgMagenta = { 45, 49 }, bgCyan = { 46, 49 }, bgWhite = { 47, 49 }, bgGray = { 100, 49 }, bgGrey = { 100, 49 },
    bgBlackBright = { 100, 49 }, bgRedBright = { 101, 49 }, bgGreenBright = { 102, 49 },
    bgYellowBright = { 103, 49 }, bgBlueBright = { 104, 49 }, bgMagentaBright = { 105, 49 },
    bgCyanBright = { 106, 49 }, bgWhiteBright = { 107, 49 },
}

--- Wrap `text` in the ANSI codes of `format` (a style name or a list of them): `util.styleText("red", "error")`.
function util.styleText(format, text)
    validators.validateString(text, "text")
    local formats = type(format) == "table" and format or { format }
    local left, right = "", ""
    for _, name in ipairs(formats) do
        local style = type(name) == "string" and STYLES[name] or nil
        if style == nil then
            local names = {}
            for key in pairs(STYLES) do names[#names + 1] = key end
            table.sort(names)
            errors.raise(errors.invalidArgValue("format", name, "must be one of: " .. table.concat(names, ", ")))
        end
        left = left .. "\27[" .. style[1] .. "m"
        right = "\27[" .. style[2] .. "m" .. right
    end
    return left .. text .. right
end

local function deepEqual(a, b, seen)
    if rawequal(a, b) then return true end
    if a ~= a and b ~= b then return true end
    if type(a) ~= "table" or type(b) ~= "table" then return false end
    if getmetatable(a) ~= getmetatable(b) then return false end
    local pairsOfA = seen[a]
    if pairsOfA ~= nil and pairsOfA[b] then return true end
    if pairsOfA == nil then
        pairsOfA = {}
        seen[a] = pairsOfA
    end
    pairsOfA[b] = true
    for key, value in next, a do
        local other = rawget(b, key)
        if other == nil or not deepEqual(value, other, seen) then return false end
    end
    for key in next, b do
        if rawget(a, key) == nil then return false end
    end
    return true
end

--- Whether two values are deeply equal: tables with the same metatable and equal entries (keys by identity),
--- cycles allowed; nan equals nan.
function util.isDeepStrictEqual(a, b)
    return deepEqual(a, b, {})
end

--- The callback form of a function that may wait (a task function): the returned function takes a Node-style
--- `function(err, ...)` last, runs `fn` with the other arguments as a task of its own, and calls back with its
--- results or its error. A failure with `false` or nil becomes `ERR_FALSY_VALUE_REJECTION` with that `reason`.
function util.callbackify(fn)
    validators.validateFunction(fn, "original")
    local async = require("internal/async")
    return function(...)
        local args = table.pack(...)
        local callback = args[args.n]
        if type(callback) ~= "function" then
            errors.raise(errors.invalidArgType("last argument", "function", callback))
        end
        async.run(function()
            local results = table.pack(pcall(fn, table.unpack(args, 1, args.n - 1)))
            if results[1] then return table.unpack(results, 2, results.n) end
            local reason = results[2]
            if not reason then
                errors.raise(errors.new("Error", "ERR_FALSY_VALUE_REJECTION",
                    "Promise was rejected with a falsy value", 1, { reason = reason }))
            end
            error(reason, 0)
        end):detach():onComplete(function(err, ...)
            if err ~= nil then callback(err) else callback(nil, ...) end
        end)
    end
end

local warnedCodes = {}

--- Wrap `fn` so that its first call prints a DeprecationWarning (`msg`) through process.emitWarning; with `code`, the
--- warning is printed once for all functions sharing it.
function util.deprecate(fn, msg, code)
    validators.validateFunction(fn, "fn")
    local warned = false
    return function(...)
        if not warned and not (code ~= nil and warnedCodes[code]) then
            warned = true
            if code ~= nil then warnedCodes[code] = true end
            process.emitWarning(msg, "DeprecationWarning", code)
        end
        return fn(...)
    end
end

--- Whether NODE_DEBUG (comma or space separated, `*` wildcards, any case) names `section`.
local function debugEnabled(section)
    local setting = process.env.NODE_DEBUG
    if setting == nil then return false end
    local name = string.lower(section)
    for word in string.gmatch(setting, "[^%s,]+") do
        local pattern = "^" .. string.gsub(string.lower(word), "[%^%$%(%)%%%.%[%]%+%-%?%*]", function(c)
            return c == "*" and ".*" or "%" .. c
        end) .. "$"
        if string.find(name, pattern) then return true end
    end
    return false
end

--- A logger for `section` that writes `SECTION <pid>: message` to stderr when the environment variable NODE_DEBUG
--- names the section (`NODE_DEBUG=services,net*`), and does nothing otherwise. Call it like a function; `enabled`
--- tells whether it writes.
function util.debuglog(section, callback)
    validators.validateString(section, "section")
    local enabled
    local function isEnabled()
        if enabled == nil then enabled = debugEnabled(section) end
        return enabled
    end
    local logger = setmetatable({}, {
        __call = function(_, ...)
            if not isEnabled() then return end
            process.stderr:write(string.upper(section) .. " " .. process.pid .. ": " .. inspect.format(...) .. "\n")
        end,
        __index = function(_, key)
            if key == "enabled" then return isEnabled() end
        end,
    })
    if callback ~= nil then callback(logger) end
    return logger
end

util.debug = util.debuglog

--- Where a `.env` line's quoted value ends: the index of the closing quote, or nil.
local function closingQuote(text, start, quote)
    local i = start
    while i <= #text do
        local c = string.sub(text, i, i)
        if c == "\\" and string.sub(text, i + 1, i + 1) == quote then
            i = i + 2
        elseif c == quote then
            return i
        else
            i = i + 1
        end
    end
    return nil
end

local function trim(text)
    return (string.match(text, "^%s*(.-)%s*$"))
end

--- Parse the content of a `.env` file: `KEY=value` lines, `export KEY=…`, `#` comments, single / double / backtick
--- quotes (double quotes expand `\n`), multi-line quoted values.
function util.parseEnv(content)
    validators.validateString(content, "content")
    local text = string.gsub(content, "\r\n?", "\n")
    local result = {}
    local pos = 1
    while pos <= #text do
        local lineEnd = string.find(text, "\n", pos, true) or #text + 1
        local nextPos = lineEnd + 1
        local key, valueStart = string.match(text, "^[ \t]*([%w_%.%-]+)[ \t]*=[ \t]*()", pos)
        local exported, exportedStart = string.match(text, "^[ \t]*export[ \t]+([%w_%.%-]+)[ \t]*=[ \t]*()", pos)
        if exported ~= nil then key, valueStart = exported, exportedStart end
        if key ~= nil and valueStart <= lineEnd then
            local value
            local quote = string.sub(text, valueStart, valueStart)
            if quote == "'" or quote == '"' or quote == "`" then
                local close = closingQuote(text, valueStart + 1, quote)
                if close ~= nil then
                    local restEnd = string.find(text, "\n", close + 1, true) or #text + 1
                    local rest = string.sub(text, close + 1, restEnd - 1)
                    if string.find(rest, "^[ \t]*$") or string.find(rest, "^[ \t]*#") then
                        value = string.sub(text, valueStart, close)
                        nextPos = restEnd + 1
                    end
                end
            end
            if value == nil then
                value = trim(string.match(string.sub(text, valueStart, lineEnd - 1), "^[^#]*"))
            end
            local first = string.sub(value, 1, 1)
            if (first == "'" or first == '"' or first == "`") and #value >= 2 and string.sub(value, -1) == first then
                value = string.sub(value, 2, -2)
                if first == '"' then value = string.gsub(value, "\\n", "\n") end
            end
            result[key] = value
        end
        pos = nextPos
    end
    return result
end

--- The system error names and messages by (negative, as in Node) errno: what fs errors carry as `errno`.
local SYSTEM_ERRORS = {
    { -1, "EPERM", "operation not permitted" }, { -2, "ENOENT", "no such file or directory" },
    { -3, "ESRCH", "no such process" }, { -4, "EINTR", "interrupted system call" }, { -5, "EIO", "i/o error" },
    { -9, "EBADF", "bad file descriptor" }, { -11, "EAGAIN", "resource temporarily unavailable" },
    { -12, "ENOMEM", "not enough memory" }, { -13, "EACCES", "permission denied" },
    { -16, "EBUSY", "resource busy or locked" }, { -17, "EEXIST", "file already exists" },
    { -18, "EXDEV", "cross-device link not permitted" }, { -19, "ENODEV", "no such device" },
    { -20, "ENOTDIR", "not a directory" }, { -21, "EISDIR", "illegal operation on a directory" },
    { -22, "EINVAL", "invalid argument" }, { -24, "EMFILE", "too many open files" },
    { -27, "EFBIG", "file too large" }, { -28, "ENOSPC", "no space left on device" },
    { -30, "EROFS", "read-only file system" }, { -32, "EPIPE", "broken pipe" },
    { -36, "ENAMETOOLONG", "name too long" }, { -38, "ENOSYS", "function not implemented" },
    { -39, "ENOTEMPTY", "directory not empty" }, { -40, "ELOOP", "too many symbolic links encountered" },
    { -95, "ENOTSUP", "operation not supported on socket" }, { -98, "EADDRINUSE", "address already in use" },
    { -103, "ECONNABORTED", "software caused connection abort" }, { -104, "ECONNRESET", "connection reset by peer" },
    { -105, "ENOBUFS", "no buffer space available" }, { -110, "ETIMEDOUT", "connection timed out" },
    { -111, "ECONNREFUSED", "connection refused" }, { -113, "EHOSTUNREACH", "host is unreachable" },
    { -125, "ECANCELED", "operation canceled" },
}

local function systemError(err)
    if type(err) ~= "number" then errors.raise(errors.invalidArgType("err", "number", err, 2)) end
    if err >= 0 or err % 1 ~= 0 then errors.raise(errors.outOfRange("err", "a negative integer", err, 2)) end
    for _, entry in ipairs(SYSTEM_ERRORS) do
        if entry[1] == err then return entry end
    end
    return { err, "Unknown system error " .. err, "Unknown system error " .. err }
end

--- The name of a system error number (`-2` → `"ENOENT"`), or `Unknown system error <n>`.
function util.getSystemErrorName(err)
    return systemError(err)[2]
end

--- The message of a system error number (`-2` → `"no such file or directory"`).
function util.getSystemErrorMessage(err)
    return systemError(err)[3]
end

--- Every known system error: `{ [errno] = { name, message } }`.
function util.getSystemErrorMap()
    local map = {}
    for _, entry in ipairs(SYSTEM_ERRORS) do map[entry[1]] = { entry[2], entry[3] } end
    return map
end

return util
