-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `console`: Node's console (console.ts in Lua). The module is the global console, a `Console` on process.stdout and
--- process.stderr; `console.Console` makes others. As in JS its methods are bound: `console.log(x)`, and called with
--- `:` they drop the console (as a handle's methods do).

local inspect = require("internal/inspect")
local errors = require("internal/errors")
local validators = require("internal/validators")

local SECOND, MINUTE, HOUR = 1000, 60 * 1000, 60 * 60 * 1000

local function now()
    return require("internal/system").epoch("utc")
end

local function pad(value)
    local text = tostring(value)
    return #text < 2 and "0" .. text or text
end

--- A duration in ms as Node's console.timeEnd shows it.
local function formatTime(ms)
    local hours, minutes, seconds = 0, 0, 0
    if ms >= SECOND then
        if ms >= MINUTE then
            if ms >= HOUR then
                hours = math.floor(ms / HOUR)
                ms = ms % HOUR
            end
            minutes = math.floor(ms / MINUTE)
            ms = ms % MINUTE
        end
        seconds = ms / SECOND
    end
    if hours ~= 0 or minutes ~= 0 then
        local whole, fraction = string.match(string.format("%.3f", seconds), "^(%d+)%.(%d+)$")
        local res = hours ~= 0 and hours .. ":" .. pad(minutes) or tostring(minutes)
        return res .. ":" .. pad(whole) .. "." .. fraction .. " (" .. (hours ~= 0 and "h:m" or "") .. "m:ss.mmm)"
    end
    if seconds ~= 0 then return string.format("%.3fs", seconds) end
    return (string.gsub(string.gsub(string.format("%.3f", ms), "0+$", ""), "%.$", "")) .. "ms"
end

local function isWritable(stream)
    return type(stream) == "table" and type(stream.write) == "function"
end

local function visibleLength(text)
    return #inspect.stripVTControlCharacters(text)
end

local function renderRow(row, widths)
    local out = "| "
    for i = 1, #widths do
        local cell = row[i] or ""
        local needed = (widths[i] - visibleLength(cell)) / 2
        out = out .. string.rep(" ", math.floor(needed)) .. cell .. string.rep(" ", math.ceil(needed))
        if i ~= #widths then out = out .. " | " end
    end
    return out .. " |"
end

local function renderTable(head, columns)
    local widths, longest = {}, 0
    for _, column in ipairs(columns) do
        if column.n > longest then longest = column.n end
    end
    local rows = {}
    for i = 1, #head do
        widths[i] = visibleLength(head[i])
        for j = 1, longest do
            rows[j] = rows[j] or {}
            local value = columns[i][j] or ""
            rows[j][i] = value
            if visibleLength(value) > widths[i] then widths[i] = visibleLength(value) end
        end
    end
    local dividers = {}
    for i, width in ipairs(widths) do dividers[i] = string.rep("-", width + 2) end
    local divider = "+" .. table.concat(dividers, "+") .. "+"
    local out = { divider, renderRow(head, widths), divider }
    for _, row in ipairs(rows) do out[#out + 1] = renderRow(row, widths) end
    out[#out + 1] = divider
    return table.concat(out, "\n")
end

--- The keys of a table in order: its list part, then the rest sorted.
local function orderedKeys(value)
    local keys, n = {}, 0
    while rawget(value, n + 1) ~= nil do
        n = n + 1
        keys[n] = n
    end
    local others = {}
    for key in pairs(value) do
        if not (type(key) == "number" and key >= 1 and key <= n and key % 1 == 0) then others[#others + 1] = key end
    end
    table.sort(others, function(a, b)
        if type(a) == type(b) and (type(a) == "number" or type(a) == "string") then return a < b end
        return tostring(a) < tostring(b)
    end)
    for _, key in ipairs(others) do keys[#keys + 1] = key end
    return keys
end

local Console = {}
Console.__index = Console

local function inspectOptions(self, stream)
    if self._inspectOptions ~= nil then return self._inspectOptions end
    if stream.isTTY and type(stream.columns) == "number" and stream.columns > 0 then
        return { breakLength = stream.columns }
    end
    return nil
end

local function writeTo(self, useStdout, text)
    local stream = useStdout and self._stdout or self._stderr
    if #self._groupIndent ~= 0 then
        text = self._groupIndent .. string.gsub(text, "\n", "\n" .. self._groupIndent)
    end
    text = text .. "\n"
    if not self._ignoreErrors then
        stream:write(text)
        return
    end
    pcall(stream.write, stream, text)
end

local function emit(self, useStdout, ...)
    local stream = useStdout and self._stdout or self._stderr
    writeTo(self, useStdout, inspect.formatWithOptions(inspectOptions(self, stream), ...))
end

local methods = {}

function methods.log(self, ...) emit(self, true, ...) end
function methods.warn(self, ...) emit(self, false, ...) end

function methods.dir(self, object, options)
    local base = inspectOptions(self, self._stdout) or {}
    local merged = {}
    for k, v in pairs(base) do merged[k] = v end
    for k, v in pairs(options or {}) do merged[k] = v end
    writeTo(self, true, inspect.inspect(object, merged))
end

function methods.trace(self, ...)
    local message = inspect.formatWithOptions(inspectOptions(self, self._stderr), ...)
    local lines = {}
    for line in string.gmatch(debug.traceback("", 2), "[^\n]+") do
        local frame = string.match(line, "^%s*(.-)%s*$")
        if frame ~= "" and frame ~= "stack traceback:" and not string.find(frame, "/rom/lib/console.lua", 1, true)
            and not string.find(frame, "runtime.lua:", 1, true) and not string.find(frame, "^%[C%]: in %?$") then
            lines[#lines + 1] = "    " .. frame
        end
    end
    writeTo(self, false, "Trace" .. (message == "" and "" or ": " .. message)
        .. (#lines > 0 and "\n" .. table.concat(lines, "\n") or ""))
end

function methods.assert(self, expression, ...)
    if expression then return end
    local data = table.pack(...)
    if data.n == 0 then
        emit(self, false, "Assertion failed")
    else
        data[1] = "Assertion failed: " .. tostring(data[1])
        emit(self, false, table.unpack(data, 1, data.n))
    end
end

function methods.clear(self)
    local stream = self._stdout
    if stream.isTTY then stream:write("\27[1;1H\27[0J") end
end

function methods.count(self, label)
    local key = label == nil and "default" or tostring(label)
    local count = (self._counts[key] or 0) + 1
    self._counts[key] = count
    emit(self, true, key .. ": " .. count)
end

function methods.countReset(self, label)
    local key = label == nil and "default" or tostring(label)
    if self._counts[key] == nil then
        process.emitWarning("Count for '" .. key .. "' does not exist")
        return
    end
    self._counts[key] = nil
end

function methods.group(self, ...)
    if select("#", ...) > 0 then emit(self, true, ...) end
    self._groupIndent = self._groupIndent .. string.rep(" ", self._groupIndentation)
end

methods.groupCollapsed = methods.group

function methods.groupEnd(self)
    self._groupIndent = string.sub(self._groupIndent, 1, math.max(0, #self._groupIndent - self._groupIndentation))
end

function methods.time(self, label)
    local key = label == nil and "default" or tostring(label)
    if self._timers[key] ~= nil then
        process.emitWarning("Label '" .. key .. "' already exists for console.time()")
        return
    end
    self._timers[key] = now()
end

function methods.timeEnd(self, label)
    local key = label == nil and "default" or tostring(label)
    local start = self._timers[key]
    if start == nil then
        process.emitWarning("No such label '" .. key .. "' for console.timeEnd()")
        return
    end
    self._timers[key] = nil
    emit(self, true, "%s: %s", key, formatTime(now() - start))
end

function methods.timeLog(self, label, ...)
    local key = label == nil and "default" or tostring(label)
    local start = self._timers[key]
    if start == nil then
        process.emitWarning("No such label '" .. key .. "' for console.timeLog()")
        return
    end
    emit(self, true, "%s: %s", key, formatTime(now() - start), ...)
end

--- A table's rows (its entries) and columns (the keys of the entries that are tables, or `properties`) as a grid.
function methods.table(self, data, properties)
    if properties ~= nil then validators.validateTable(properties, "properties") end
    if type(data) ~= "table" then
        emit(self, true, data)
        return
    end
    local function show(value)
        local depth = 0
        if type(value) == "table" then
            local count = 0
            for _ in pairs(value) do count = count + 1 end
            if count > 2 then depth = -1 end
        end
        return inspect.inspect(value, { depth = depth, breakLength = math.huge })
    end
    local map, order = {}, {}
    local hasPrimitives = false
    local valuesColumn = { n = 0 }
    local indexColumn = { n = 0 }
    local rows = orderedKeys(data)
    for i, index in ipairs(rows) do
        indexColumn[i] = tostring(index)
        indexColumn.n = i
        local item = data[index]
        local primitive = type(item) ~= "table"
        if properties == nil and primitive then
            hasPrimitives = true
            valuesColumn[i] = show(item)
            valuesColumn.n = i
        else
            local keys = properties or orderedKeys(item)
            for _, key in ipairs(keys) do
                if map[key] == nil then
                    map[key] = { n = 0 }
                    order[#order + 1] = key
                end
                local column = map[key]
                column[i] = (primitive or item[key] == nil) and "" or show(item[key])
                column.n = i
            end
        end
    end
    local head, columns = { "(index)" }, { indexColumn }
    for _, key in ipairs(order) do
        head[#head + 1] = tostring(key)
        columns[#columns + 1] = map[key]
    end
    if hasPrimitives then
        head[#head + 1] = "Values"
        columns[#columns + 1] = valuesColumn
    end
    emit(self, true, renderTable(head, columns))
end

methods.info = methods.log
methods.debug = methods.log
methods.dirxml = methods.log
methods.error = methods.warn

--- A console writing to `stdout` and `stderr` (anything with `write(self, text)`): `Console.new(stdout, stderr?,
--- ignoreErrors?)` or `Console.new({ stdout, stderr?, ignoreErrors?, inspectOptions?, colorMode?, groupIndentation? })`.
function Console.new(options, stderr, ignoreErrors)
    local opts
    if type(options) ~= "table" or isWritable(options) then
        opts = { stdout = options, stderr = stderr, ignoreErrors = ignoreErrors }
    else
        opts = options
    end
    local stdout = opts.stdout
    local errStream = opts.stderr == nil and stdout or opts.stderr
    if not isWritable(stdout) then
        errors.raise(errors.new("TypeError", "ERR_CONSOLE_WRITABLE_STREAM",
            "Console expects a writable stream instance for stdout", 2))
    end
    if not isWritable(errStream) then
        errors.raise(errors.new("TypeError", "ERR_CONSOLE_WRITABLE_STREAM",
            "Console expects a writable stream instance for stderr", 2))
    end
    local groupIndentation = opts.groupIndentation == nil and 2 or opts.groupIndentation
    validators.validateInteger(groupIndentation, "groupIndentation", 0, 1000)
    local colorMode = opts.colorMode == nil and "auto" or opts.colorMode
    if colorMode ~= "auto" and type(colorMode) ~= "boolean" then
        errors.raise(errors.invalidArgValue("colorMode", colorMode, "must be 'auto', true or false", 2))
    end

    local self = setmetatable({
        _stdout = stdout,
        _stderr = errStream,
        _ignoreErrors = opts.ignoreErrors ~= false,
        _inspectOptions = opts.inspectOptions,
        _colorMode = colorMode,
        _groupIndentation = groupIndentation,
        _groupIndent = "",
        _counts = {},
        _timers = {},
    }, Console)
    -- Bound, as in JS; a call with ":" passes the console first, which is dropped.
    for name, method in pairs(methods) do
        self[name] = function(first, ...)
            if rawequal(first, self) then return method(self, ...) end
            return method(self, first, ...)
        end
    end
    return self
end

--- The current process's streams, looked up on each write.
local function currentStream(name)
    return setmetatable({
        write = function(_, chunk) return process[name]:write(chunk) end,
    }, { __index = function(_, key) return process[name][key] end })
end

local console = Console.new({ stdout = currentStream("stdout"), stderr = currentStream("stderr") })
console.Console = Console

return console
