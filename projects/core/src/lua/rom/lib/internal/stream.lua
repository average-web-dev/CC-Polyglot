-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `internal/stream`: the standard streams of a Lua process as Lua files (20.L L7 B2): `process.stdin` / `stdout` /
--- `stderr` (also `io.stdin` & co.), a TTY's streams (`tty`) and a child's pipes (`child_process`). A reader has
--- Lua's `read` / `lines`, a writer `write` / `flush` / `setvbuf`, both `close` and `seek`. Waiting (a read, a write to
--- a full pipe) happens in the calling task, so the process's other tasks go on; outside a task it blocks the process.
--- A reader also gives its keys, mouse reports and pastes as events ("keydown", "keyup", "mouse", "paste"): while one
--- of them has a listener the stream is in event mode, and `read` raises (a misuse). A Lua process runs one program, so
--- a stream has one owner: its listeners are this process's.

local events = require("events")
local bus = require("internal/events")
local loop = require("internal/loop")
local tasks = require("internal/async")
local keys = require("internal/keys")
local CSI = require("internal/csi")
local errors = require("internal/errors")
local validators = require("internal/validators")
local kernel = require("internal/kernel")
local internalProcess = require("internal/process")
local pty = require("internal/pty")
local timers = require("internal/timer")
-- Held from the start: CraftOS removes these globals once the streams exist (`boot.lua`).
local process = process

local EventEmitter = events.EventEmitter
local M = {}

--- The events of a reader: its input decoded (event mode).
local KEY_EVENTS = { keydown = true, keyup = true, mouse = true, paste = true }
local KEY_EVENT_NAMES = "keydown, keyup, mouse or paste"
--- The events of a TTY's writer.
local WRITE_EVENTS = { resize = true }

--- The kitty keyboard flags a TTY in raw mode asks for: disambiguate, event types, all keys, text.
local KITTY_FLAGS = 1 + 2 + 8 + 16

local function describe(self)
    if self._closed then return "file (closed)" end
    return "file (" .. (self.isTTY and "tty" or "pipe") .. ", fd " .. self.fd .. ")"
end

--- A class whose instances read some fields through `getters` (JS's getters: `stream.columns`); a subclass has its
--- base's getters and `__tostring` too.
local function class(base, getters)
    local all = {}
    for key, getter in pairs(base and rawget(base, "_getters") or {}) do all[key] = getter end
    for key, getter in pairs(getters or {}) do all[key] = getter end
    local cls = setmetatable({ _getters = all }, { __index = base })
    cls.__index = function(self, key)
        local getter = all[key]
        if getter ~= nil then return getter(self) end
        return cls[key]
    end
    cls.__tostring = base and rawget(base, "__tostring") or nil
    return cls
end

local function checkOpen(self, level)
    if self._closed then error("attempt to use a closed file", level or 3) end
end

local function checkEvent(event, allowed, names, level)
    if allowed[event] == nil then
        errors.raise(errors.invalidArgValue("event", event, "must be " .. names, level + 1))
    end
end

local function systemError(code, description, syscall)
    return errors.new("Error", code, code .. ": " .. description .. ", " .. syscall, 3, { syscall = syscall })
end

--- Wait in the calling task for the bus event `event` about `id` (a pipe); the process stays alive meanwhile
--- (unless `refd` is false).
local function waitEvent(event, id, refd)
    local handle = loop.handle()
    if refd == false then loop.handleRef(handle, false) end
    local ok, err = pcall(tasks.await, 1, function(done)
        local function listener(got)
            if got ~= id then return end
            bus.off(event, listener)
            done()
        end
        bus.on(event, listener)
        return { close = function() bus.off(event, listener) end }
    end)
    loop.handleClose(handle)
    if not ok then error(err, 0) end
end

--- A number as Lua's files write it.
local function numberText(value)
    return string.format(value % 1 == 0 and "%d" or "%.14g", value)
end

-- ── Reading ──────────────────────────────────────────────────────────────────────

local ReadStream = class(EventEmitter, {
    isRaw = function() return false end,
})
ReadStream._file = true
ReadStream.__tostring = describe
M.ReadStream = ReadStream

--- A reader of a native pipe. `options.accept()`: whether pushed input is for this process (a TTY's foreground);
--- `options.onFlowing(flowing)`: called when event mode starts or stops.
function ReadStream.new(pipe, options)
    return setmetatable({
        fd = 0, isTTY = false, _pipe = pipe, _pipeId = pipe:getId(), _options = options or {}, _refd = true,
        _buffer = "", _ended = false, _closed = false, _flowing = false,
    }, ReadStream)
end

--- Whether the end of input ends the stream (a pipe; a TTY stays usable after Ctrl+D).
function ReadStream:_endsAtEof() return true end

--- What a read gets for what the pipe delivered ("" to skip it).
function ReadStream:_decodeData(data) return data end

--- Whether a key's sequence may arrive in pieces (anything but a device's TTY, whose keys arrive whole).
function ReadStream:_mayArriveSplit() return true end

--- Whether the terminal reports the mouse in pixels (only a TTY's input can).
function ReadStream:isMousePixels() return false end

--- A pipe has no modes: nothing to switch (a TTY's stream switches raw mode).
function ReadStream:setRawMode() return self end

--- Keep the process alive while the stream waits or is in event mode (the default).
function ReadStream:ref()
    self._refd = true
    self:_sync()
    return self
end

--- Let the process end while the stream waits or is in event mode.
function ReadStream:unref()
    self._refd = false
    self:_sync()
    return self
end

local function inEventMode(self)
    for event in pairs(KEY_EVENTS) do
        if EventEmitter.listenerCount(self, event) > 0 then return true end
    end
    return false
end

local function atEnd(self)
    if self:_endsAtEof() then self._ended = true end
    return false
end

--- Wait for more input into the buffer: true, or false at the end of input.
function ReadStream:_waitChunk()
    if self._ended then return false end
    local pipe = self._pipe
    while true do
        local data = pipe:tryRead()
        if data == nil then return atEnd(self) end
        if data == "" then
            if not tasks.inTask() then
                -- Outside a task a read blocks the process, as on any Lua.
                data = pipe:read()
                if data == nil then return atEnd(self) end
            elseif pipe:notifyReadable() then
                waitEvent("pipe_readable", self._pipeId, self._refd)
            end
        end
        if data ~= "" then
            data = self:_decodeData(data)
            if data ~= "" then
                self._buffer = self._buffer .. data
                return true
            end
        end
    end
end

local function take(self, count)
    local taken = string.sub(self._buffer, 1, count)
    self._buffer = string.sub(self._buffer, count + 1)
    return taken
end

local function readLine(self, keepNewline)
    local searched = 0
    while true do
        local newline = string.find(self._buffer, "\n", searched + 1, true)
        if newline ~= nil then
            local line = take(self, newline)
            return keepNewline and line or string.sub(line, 1, -2)
        end
        searched = #self._buffer
        if not self:_waitChunk() then
            if self._buffer == "" then return nil end
            return take(self, #self._buffer)
        end
    end
end

local function numeral(text)
    local found = string.match(text, "^[%+%-]?0[xX]%x*%.?%x*") or string.match(text, "^[%+%-]?%d*%.?%d*")
    local exponent = found ~= "" and string.match(text, "^[eE][%+%-]?%d*", #found + 1) or nil
    return exponent ~= nil and found .. exponent or found
end

local function readNumber(self)
    while true do
        self._buffer = string.gsub(self._buffer, "^%s+", "")
        if self._buffer ~= "" or not self:_waitChunk() then break end
    end
    -- A numeral may go on in the next chunk (keys typed in raw mode arrive one by one).
    local text = numeral(self._buffer)
    while text == self._buffer and text ~= "" and self:_waitChunk() do text = numeral(self._buffer) end
    take(self, #text)
    return tonumber(text)
end

local function readFormat(self, format, i)
    if type(format) == "number" then
        local count = math.max(0, math.floor(format))
        while #self._buffer < math.max(count, 1) and self:_waitChunk() do end
        if self._buffer == "" then return nil end
        return take(self, count)
    end
    if type(format) ~= "string" then error("bad argument #" .. i .. " to 'read' (invalid format)", 3) end
    local kind = string.sub(string.gsub(format, "^%*", ""), 1, 1)
    if kind == "l" then return readLine(self, false) end
    if kind == "L" then return readLine(self, true) end
    if kind == "n" then return readNumber(self) end
    if kind == "a" then
        while self:_waitChunk() do end
        return take(self, #self._buffer)
    end
    error("bad argument #" .. i .. " to 'read' (invalid format)", 3)
end

local function checkReadable(self)
    checkOpen(self, 4)
    if inEventMode(self) then
        errors.raise(errors.new("Error", "ERR_INVALID_STATE",
            "read: the stream is in event mode (it has a " .. KEY_EVENT_NAMES .. " listener)", 3))
    end
end

--- Read in the formats ("l" a line, "L" with its newline, "n" a number, "a" the rest, a count of bytes; "l" by
--- default): nil for the first one that finds nothing (the end of input), and none after it. On a TTY in cooked mode
--- input comes a line at a time; in raw mode keys come as a terminal traditionally sends them.
function ReadStream:read(...)
    checkReadable(self)
    local count = select("#", ...)
    if count == 0 then return readLine(self, false) end
    local results = {}
    for i = 1, count do
        local value = readFormat(self, (select(i, ...)), i)
        results[i] = value
        if value == nil then return table.unpack(results, 1, i) end
    end
    return table.unpack(results, 1, count)
end

--- An iterator reading in the formats ("l" by default) until the end of input.
function ReadStream:lines(...)
    checkReadable(self)
    local formats = table.pack(...)
    return function()
        if self._closed then error("file is already closed", 2) end
        return self:read(table.unpack(formats, 1, formats.n))
    end
end

--- A stream has no position: nil and ESPIPE.
function ReadStream:seek()
    checkOpen(self)
    return nil, systemError("ESPIPE", "illegal seek", "seek")
end

--- Close the stream: nothing more is read, its listeners are removed (a pipe ends for its writer too; a TTY's input
--- stays the TTY's).
function ReadStream:close()
    checkOpen(self)
    self._closed = true
    self._buffer = ""
    self:_dropListeners()
    self:_closePipe()
    return true
end

function ReadStream:_closePipe() self._pipe:close() end

--- Wait until input is available and return it as the terminal reported it (kitty sequences included; what a read
--- left first), or nil at the end of input. Blocks the process (term's and readline's blocking reads).
function ReadStream:_readRaw()
    if self._buffer ~= "" then return take(self, #self._buffer) end
    return self._pipe:read()
end

--- What can be read now, as the terminal reported it, without waiting ("" for nothing, nil at the end).
function ReadStream:_tryReadRaw()
    if self._buffer ~= "" then return take(self, #self._buffer) end
    return self._pipe:tryRead()
end

--- Whether a key's sequence may arrive in pieces (a virtual TTY, a pipe).
function ReadStream:mayArriveSplit() return self:_mayArriveSplit() end

--- Drop what was written but not read yet.
function ReadStream:discard()
    self._buffer = ""
    while true do
        local data = self._pipe:tryRead()
        if data == nil or data == "" then return end
    end
end

function ReadStream:_dropListeners()
    for event in pairs(KEY_EVENTS) do EventEmitter.removeAllListeners(self, event) end
    self:_sync()
end

--- In event mode the pipe pushes its input (`pipe_data`), and the stream keeps the process alive unless unref'd.
function ReadStream:_sync()
    local want = inEventMode(self) and not self._closed
    if want ~= self._flowing then
        self._flowing = want
        self._pipe:setFlowing(want)
        if self._options.onFlowing ~= nil then self._options.onFlowing(want) end
    end
    if want and self._wrapper == nil then
        self._wrapper = function(pipe, data) self:_pushed(pipe, data) end
        bus.on("pipe_data", self._wrapper)
        self._handle = loop.handle()
        -- A push that reached nobody (its reader was killed meanwhile) is never acknowledged: let it go on.
        self._pipe:acknowledge()
    elseif not want and self._wrapper ~= nil then
        bus.off("pipe_data", self._wrapper)
        loop.handleClose(self._handle)
        self._wrapper, self._handle = nil, nil
        if self._timer ~= nil then self._timer:cancel() end
        self._timer = nil
    end
    if self._handle ~= nil then loop.handleRef(self._handle, self._refd) end
end

function ReadStream:_pushed(pipe, data)
    if pipe ~= self._pipeId then return end
    local accept = self._options.accept
    local ok, err = true, nil
    if accept == nil or accept() then ok, err = pcall(self._deliver, self, data) end
    -- Acknowledged once handled: the pipe may push the next chunk. A reader that is busy receives none, so the pipe
    -- fills up and holds back its writer.
    self._pipe:acknowledge()
    if not ok then error(err, 0) end
end

function ReadStream:_deliver(data)
    if data == nil then
        -- The end of a pipe's input ends event mode, so that the process may end.
        if self:_endsAtEof() then
            self._ended = true
            self:_dropListeners()
        end
        return
    end
    self:_deliverKeys(data)
    self:_sync()
end

--- Deliver the input in `data` to the key, mouse and paste listeners, one input at a time and in order.
function ReadStream:_deliverKeys(data)
    local function options(text)
        return { mousePixels = keys.hasSgrMouse(text) and self:isMousePixels() }
    end
    if not self:_mayArriveSplit() then
        self:_dispatchKeys(keys.decodeInput(data, options(data)))
        return
    end
    local decoder = self._decoder
    if decoder == nil then
        decoder = keys.InputDecoder.new()
        self._decoder = decoder
    end
    if self._timer ~= nil then self._timer:cancel() end
    self._timer = nil
    self:_dispatchKeys(decoder:feed(data, options(decoder.pending .. data)))
    if decoder:timesOut() then
        self._timer = timers.after(keys.SEQUENCE_TIMEOUT_MS, function()
            self._timer = nil
            self:_dispatchKeys(decoder:flush(options(decoder.pending)))
        end)
        self._timer:unref()
    end
end

function ReadStream:_dispatchKeys(inputs)
    for _, input in ipairs(inputs) do EventEmitter.emit(self, input.type, input) end
end

--- Add a listener of "keydown", "keyup", "mouse" or "paste": the stream is in event mode while one is added.
function ReadStream:on(event, listener)
    checkOpen(self)
    checkEvent(event, KEY_EVENTS, KEY_EVENT_NAMES, 2)
    EventEmitter.on(self, event, listener)
    self:_sync()
    return self
end

function ReadStream:once(event, listener)
    checkOpen(self)
    checkEvent(event, KEY_EVENTS, KEY_EVENT_NAMES, 2)
    EventEmitter.once(self, event, listener)
    self:_sync()
    return self
end

function ReadStream:off(event, listener)
    EventEmitter.off(self, event, listener)
    self:_sync()
    return self
end

function ReadStream:removeAllListeners(event)
    EventEmitter.removeAllListeners(self, event)
    self:_sync()
    return self
end

--- A TTY's input: raw mode, the keyboard protocol, and keys for a read as a terminal traditionally sends them.
local TtyReadStream = class(ReadStream, {
    isRaw = function(self) return self._tty:isRaw() end,
})
M.TtyReadStream = TtyReadStream

--- `options.pipe`: read another pipe than the TTY's input (keys still decoded as the TTY's).
function TtyReadStream.new(tty, options)
    options = options or {}
    local self = ReadStream.new(options.pipe or tty:getStdin(), options)
    self.isTTY = true
    self._tty = tty
    self._ownPipe = options.pipe == nil
    self._protocol = "kitty"
    self._keyboardPushed = false
    return setmetatable(self, TtyReadStream)
end

function TtyReadStream:_endsAtEof() return false end
function TtyReadStream:_decodeData(data) return keys.toLegacy(data) end
function TtyReadStream:_mayArriveSplit() return not self._ownPipe or self._tty:isResizable() end
function TtyReadStream:isMousePixels() return self._tty:isMousePixels() end
--- A terminal's input outlives its programs: closing drops this process's listeners, never the TTY's pipe.
function TtyReadStream:_closePipe() end

function TtyReadStream:setRawMode(mode)
    self._tty:setRaw(not not mode)
    self:_syncKeyboard()
    return self
end

--- How the terminal reports keys in raw mode: "kitty" (the default; presses, repeats and releases, so "keyup") or
--- "legacy" (presses only).
function TtyReadStream:setKeyboardProtocol(protocol)
    validators.validateOneOf(protocol, "protocol", { "kitty", "legacy" })
    self._protocol = protocol
    self:_syncKeyboard()
    return self
end

function TtyReadStream:getKeyboardProtocol() return self._protocol end

--- In raw mode with "kitty", ask the terminal for it, and undo that otherwise (only on a device's TTY).
function TtyReadStream:_syncKeyboard()
    if not self._ownPipe or self._tty:getCursorColumn() == nil then return end
    local want = self._tty:isRaw() and self._protocol == "kitty"
    if want == self._keyboardPushed then return end
    self._keyboardPushed = want
    self._tty:getStdout():write(want and CSI.pushKeyboardFlags(KITTY_FLAGS) or CSI.popKeyboardFlags())
end

-- ── Writing ──────────────────────────────────────────────────────────────────────

local Writable = class(nil)
Writable._file = true
Writable.__tostring = describe
M.Writable = Writable

local function newWritable(cls, fd, fields)
    fields.fd, fields.isTTY = fd, fields.isTTY or false
    fields._closed, fields._buffering, fields._held, fields._corks = false, "no", {}, 0
    return setmetatable(fields, cls)
end

function Writable:_endStream() end

--- Send what is held: true, or nil and the error.
function Writable:_flushHeld()
    if #self._held == 0 then return true end
    local data = table.concat(self._held)
    self._held = {}
    return self:_writeChunk(data)
end

--- Write strings and numbers: the stream, for more calls, or nil and the error (`EPIPE`: the reader closed a
--- pipe). How soon it goes out is `setvbuf`'s ("no" by default: at once).
function Writable:write(...)
    checkOpen(self)
    local count = select("#", ...)
    local texts = {}
    for i = 1, count do
        local value = select(i, ...)
        local kind = type(value)
        if kind == "number" then
            value = numberText(value)
        elseif kind ~= "string" then
            error("bad argument #" .. i .. " to 'write' (string expected, got " .. kind .. ")", 2)
        end
        texts[i] = value
    end
    local newline = false
    for i = 1, count do
        self._held[#self._held + 1] = texts[i]
        newline = newline or string.find(texts[i], "\n", 1, true) ~= nil
    end
    if self._corks == 0 and (self._buffering == "no" or (self._buffering == "line" and newline)) then
        local ok, err = self:_flushHeld()
        if not ok then return nil, err end
    end
    return self
end

--- Send what is buffered: true, or nil and the error.
function Writable:flush()
    checkOpen(self)
    if self._corks > 0 then return true end
    return self:_flushHeld()
end

--- How much is buffered before it is sent: "no" (each write, the default), "full" (until flush or close) or "line"
--- (each line).
function Writable:setvbuf(mode)
    checkOpen(self)
    validators.validateOneOf(mode, "mode", { "no", "full", "line" })
    self._buffering = mode
    if mode == "no" and self._corks == 0 then self:_flushHeld() end
    return true
end

function Writable:seek()
    checkOpen(self)
    return nil, systemError("ESPIPE", "illegal seek", "seek")
end

--- Send what is buffered and end the stream (a pipe's reader gets the end of input): true, or nil and the error;
--- closed also when the write fails.
function Writable:close()
    checkOpen(self)
    self._corks = 0
    local ok, err = self:_flushHeld()
    self._closed = true
    self:_endStream()
    if not ok then return nil, err end
    return true
end

--- Keep the following writes until as many `_uncork` calls, then send them as one (term's tabulate).
function Writable:_cork()
    self._corks = self._corks + 1
end

function Writable:_uncork()
    if self._corks == 0 then return end
    self._corks = self._corks - 1
    if self._corks == 0 then self:_flushHeld() end
end

--- A pipe or a file shows no colours (a TTY's stream answers for its TTY).
function Writable:hasColors() return false end

--- The writable end of a native pipe.
local PipeWriteStream = class(Writable)
M.PipeWriteStream = PipeWriteStream

function PipeWriteStream.new(pipe, fd)
    return newWritable(PipeWriteStream, fd or 1, { pipe = pipe })
end

function PipeWriteStream:_writeChunk(data)
    local pipe = self.pipe
    -- A write larger than the pipe goes in pieces of its capacity, each after the reader caught up, so the pipe never
    -- has to take more than it may hold beyond its capacity.
    local capacity = pipe:getCapacity()
    local from = 1
    repeat
        -- A full pipe waits until its reader caught up: in the task, or else the process.
        while pipe:isFull() and not pipe:isEnded() do
            if not tasks.inTask() then
                pipe:waitDrain()
            elseif pipe:notifyDrain() then
                waitEvent("pipe_drain", pipe:getId(), true)
            end
        end
        local piece = string.sub(data, from, from + capacity - 1)
        if not pipe:write(piece) then return self:_writeFailed() end
        from = from + capacity
    until from > #data
    return true
end

function PipeWriteStream:_writeFailed()
    local pipe = self.pipe
    if not pipe:isEnded() then
        return nil, errors.new("Error", "ENOBUFS", "ENOBUFS: the pipe is full and its reader does not read", 2)
    end
    if not self._endedHere and self.onBrokenPipe ~= nil then self.onBrokenPipe() end
    return nil, systemError("EPIPE", "broken pipe", "write")
end

function PipeWriteStream:_endStream()
    self._endedHere = true
    self.pipe:close()
end

--- Writes through the process's own output (a file the kernel opened for it, or nothing).
local OutputWriteStream = class(Writable)
M.OutputWriteStream = OutputWriteStream

function OutputWriteStream.new(fd)
    return newWritable(OutputWriteStream, fd, {})
end

function OutputWriteStream:_writeChunk(data)
    internalProcess.write(self.fd, data)
    return true
end

--- What programs write to a TTY (`stdout` or `stderr`). A BEL emits the bus event `tty_bell` (once per write).
local TtyWriteStream = class(Writable, {
    columns = function(self) return self._tty:getSize().columns end,
    rows = function(self) return self._tty:getSize().rows end,
})
M.TtyWriteStream = TtyWriteStream

function TtyWriteStream.new(tty, pipe, fd)
    return newWritable(TtyWriteStream, fd, { isTTY = true, _tty = tty, _pipe = pipe, _resize = {} })
end

function TtyWriteStream:_writeChunk(data)
    self._pipe:write(data)
    if string.find(data, "\7", 1, true) then bus.emit("tty_bell", self._tty:getId()) end
    return true
end

--- A TTY is not ended by its programs: close() sends what is buffered, and the stream stays open.
function TtyWriteStream:close()
    checkOpen(self)
    self._corks = 0
    return self:_flushHeld()
end

--- Move the cursor to column `x` (from 1), and row `y` (from 1) if given.
function TtyWriteStream:cursorTo(x, y)
    return self:write(CSI.cursorTo(x, y))
end

function TtyWriteStream:moveCursor(dx, dy)
    local data = CSI.moveCursor(dx, dy)
    if data == "" then return self end
    return self:write(data)
end

function TtyWriteStream:clearLine(dir) return self:write(CSI.clearLine(dir)) end
function TtyWriteStream:clearScreenDown() return self:write(CSI.clearScreenDown) end

--- `{ columns, rows }`.
function TtyWriteStream:getWindowSize()
    local size = self._tty:getSize()
    return { size.columns, size.rows }
end

function TtyWriteStream:hasColors(count)
    local n = type(count) == "number" and count or 16
    return n <= (self._tty:isColor() and 16 or 2)
end

function TtyWriteStream:getColorDepth() return self._tty:isColor() and 4 or 1 end

--- The colour `index` (0–15) shows on the device, as `{ r, g, b, a }` (0–255, alpha 1), or nil for a virtual TTY.
function TtyWriteStream:getPaletteColor(index)
    validators.validateInteger(index, "index", 0, 15)
    local rgb = self._tty:getPaletteColor(index)
    if rgb == nil then return nil end
    return { r = math.floor(rgb / 65536) % 256, g = math.floor(rgb / 256) % 256, b = rgb % 256, a = 1 }
end

function TtyWriteStream:hasFramebuffer() return self._tty:hasFramebuffer() end
function TtyWriteStream:openFramebuffer() return self._tty:openFramebuffer() end

--- "resize" listeners are bus listeners of `tty_resize`, for this TTY.
local function addResize(self, listener, once)
    validators.validateFunction(listener, "listener")
    local id = self._tty:getId()
    local entry = { fn = listener }
    entry.native = function(tty)
        if tty ~= id then return end
        if once then self:off("resize", listener) end
        listener(self)
    end
    self._resize[#self._resize + 1] = entry
    bus.on("tty_resize", entry.native)
    return self
end

--- Add a "resize" listener: it runs with the stream when the TTY changes its size.
function TtyWriteStream:on(event, listener)
    checkEvent(event, WRITE_EVENTS, "resize", 2)
    return addResize(self, listener, false)
end

function TtyWriteStream:once(event, listener)
    checkEvent(event, WRITE_EVENTS, "resize", 2)
    return addResize(self, listener, true)
end

function TtyWriteStream:off(event, listener)
    if event ~= "resize" then return self end
    for i = #self._resize, 1, -1 do
        if self._resize[i].fn == listener then
            bus.off("tty_resize", self._resize[i].native)
            table.remove(self._resize, i)
            break
        end
    end
    return self
end

function TtyWriteStream:removeAllListeners(event)
    if event == nil or event == "resize" then
        for _, entry in ipairs(self._resize) do bus.off("tty_resize", entry.native) end
        self._resize = {}
    end
    return self
end

function TtyWriteStream:emit(event, ...)
    if event ~= "resize" then return false end
    local snapshot = { table.unpack(self._resize) }
    for _, entry in ipairs(snapshot) do entry.fn(self, ...) end
    return #snapshot > 0
end

function TtyWriteStream:listenerCount(event)
    if event == "resize" then return #self._resize end
    return 0
end

--- "file" or "closed file" for a stream, else nil (io.type).
function M.type(value)
    if type(value) ~= "table" then return nil end
    local class = getmetatable(value)
    if type(class) ~= "table" or not class._file then return nil end
    return value._closed and "closed file" or "file"
end


-- ── TTYs ─────────────────────────────────────────────────────────────────────────

local TTY = class(nil, {
    columns = function(self) return self.handle:getSize().columns end,
    rows = function(self) return self.handle:getSize().rows end,
    isRaw = function(self) return self.handle:isRaw() end,
})
M.TTY = TTY

local function newTTY(handle, options)
    options = options or {}
    local self = setmetatable({ handle = handle }, TTY)
    -- A device shows the cursor while its stdin is read (a virtual TTY's output gets no cursor sequences).
    local onFlowing = options.onFlowing
    if onFlowing == nil and handle:getCursorColumn() ~= nil then
        local shown = false
        onFlowing = function(flowing)
            if flowing == shown then return end
            shown = flowing
            self.stdout:write(flowing and CSI.showCursor or CSI.hideCursor)
        end
    end
    self.stdin = TtyReadStream.new(handle, { accept = options.accept, onFlowing = onFlowing, pipe = options.pipe })
    self.stdout = TtyWriteStream.new(handle, handle:getStdout(), 1)
    self.stderr = TtyWriteStream.new(handle, handle:getStderr(), 2)
    return self
end

--- A virtual TTY (not shown anywhere), default 51 × 19.
function TTY.new(columns, rows, options)
    return newTTY(pty.create(columns, rows), options)
end

--- Wrap a native TTY (`require("screen").getConsole(n)`, a monitor's).
function TTY.from(handle, options)
    return newTTY(handle, options)
end

function TTY:setRawMode(mode)
    self.stdin:setRawMode(mode)
    return self
end

function TTY:isColor() return self.handle:isColor() end
function TTY:setSize(columns, rows) self.handle:setSize(columns, rows) end
--- What programs write to `stdout` (a virtual TTY): blocks until there is some; nil once it ended.
function TTY:readOutput() return self.handle:getStdout():read() end
function TTY:readErrorOutput() return self.handle:getStderr():read() end
--- Type into the TTY: the text passes its line discipline, as if typed.
function TTY:input(text) self.handle:getStdin():write(text) end
--- The cursor column of the device showing this TTY (from 1), or nil for a virtual one.
function TTY:cursorColumn() return self.handle:getCursorColumn() end
function TTY:hasFramebuffer() return self.handle:hasFramebuffer() end
function TTY:openFramebuffer() return self.handle:openFramebuffer() end

-- ── The process's streams ────────────────────────────────────────────────────────

local ttys = {}

--- This process's TTY object for a native TTY (one per TTY, so its streams share their state).
local function ttyOf(handle)
    local id = handle:getId()
    local tty = ttys[id]
    if tty == nil then
        tty = TTY.from(handle, { accept = function() return kernel.acceptsInput(id, process.pid) end })
        ttys[id] = tty
    end
    return tty
end
M.ttyOf = ttyOf

local function input(descriptor)
    if descriptor.tty ~= nil then return ttyOf(descriptor.tty).stdin end
    if descriptor.pipe ~= nil then return ReadStream.new(descriptor.pipe) end
    -- A file as stdin is not passed by the ROM yet: it reads as empty.
    local pipe = pty.createPipe()
    pipe:close()
    return ReadStream.new(pipe)
end

local function output(descriptor, fd)
    if descriptor.tty ~= nil then
        local tty = ttyOf(descriptor.tty)
        return fd == 1 and tty.stdout or tty.stderr
    end
    if descriptor.pipe ~= nil then
        local stream = PipeWriteStream.new(descriptor.pipe, fd)
        -- As on Linux: writing to a pipe its reader closed ends the writer (`yes | head`).
        stream.onBrokenPipe = function() kernel.kill(process.pid, "SIGPIPE") end
        return stream
    end
    return OutputWriteStream.new(fd)
end

local stdio

--- The stream `name` ("stdin", "stdout", "stderr") of this process, made on first use.
function M.stdio(name)
    if stdio == nil then
        local streams = kernel.stdio()
        stdio = { stdin = input(streams.stdin), stdout = output(streams.stdout, 1), stderr = output(streams.stderr, 2) }
    end
    return stdio[name]
end

return M
