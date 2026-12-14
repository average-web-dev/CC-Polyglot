-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `internal/stream`: the streams of `tty` and `process` (internal/stream.ts and tty.ts in Lua). A Lua process runs one
--- program, so a stream has one owner: its listeners are this process's. Readers listen to the bus event `pipe_data`
--- of their native pipe and acknowledge each push; writers write to the native pipe (back-pressure: `write` returns
--- false and "drain" follows) or, for a file or nothing, through the process's own output.

local events = require("events")
local bus = require("internal/events")
local loop = require("internal/loop")
local keys = require("internal/keys")
local CSI = require("internal/csi")
local errors = require("internal/errors")
local validators = require("internal/validators")
local kernel = require("internal/kernel")
local internalProcess = require("internal/process")
local pty = require("internal/pty")
-- Held from the start: CraftOS removes these globals once the streams exist (`boot.lua`).
local process, setImmediate, setTimeout, clearTimeout = process, setImmediate, setTimeout, clearTimeout

local EventEmitter = events.EventEmitter
local M = {}

--- The events a reader gets from its pipe; the others are plain emitter events.
local STREAM_EVENTS = { data = true, ["end"] = true, keydown = true, keyup = true, mouse = true, paste = true }
local KEY_EVENTS = { keydown = true, keyup = true, mouse = true, paste = true }
--- Adding a listener of these starts the flow, as in Node (unless the stream was paused explicitly).
local STARTS_FLOW = { data = true, keydown = true, keyup = true, mouse = true }

--- The kitty keyboard flags a TTY in raw mode asks for: disambiguate, event types, all keys, text.
local KITTY_FLAGS = 1 + 2 + 8 + 16

--- A class whose instances read some fields through `getters` (JS's getters: `stream.columns`); a subclass has its
--- base's getters too.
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
    return cls
end

--- Run `fn` once the current task is done (Node's process.nextTick for a write's callback).
local function later(fn, ...)
    if type(fn) == "function" then setImmediate(fn, ...) end
end

local function validateChunk(chunk)
    if type(chunk) == "number" then return tostring(chunk) end
    if type(chunk) ~= "string" then errors.raise(errors.invalidArgType("chunk", "string", chunk, 3)) end
    return chunk
end

-- ── Reading ──────────────────────────────────────────────────────────────────────

local ReadStream = class(EventEmitter, {
    readableEnded = function(self) return self._pipe:isEnded() and self._pipe:getBuffered() == 0 end,
    isRaw = function() return false end,
})
M.ReadStream = ReadStream

--- A reader of a native pipe. `options.accept()`: whether pushed input is for this process (a TTY's foreground);
--- `options.onFlowing(flowing)`: called when the flow starts or stops.
function ReadStream.new(pipe, options)
    return setmetatable({
        fd = 0, isTTY = false, readable = true, readableFlowing = nil,
        _pipe = pipe, _pipeId = pipe:getId(), _options = options or {}, _refd = true,
    }, ReadStream)
end

--- Whether the end of input ends the stream (a pipe; a TTY stays usable after Ctrl+D).
function ReadStream:_endsAtEof() return true end

--- What a "data" listener or readSync gets for what the pipe delivered ("" to skip it).
function ReadStream:_decodeData(data) return data end

--- Whether a key's sequence may arrive in pieces (anything but a device's TTY, whose keys arrive whole).
function ReadStream:_mayArriveSplit() return true end

--- Whether the terminal reports the mouse in pixels (only a TTY's input can).
function ReadStream:isMousePixels() return false end

function ReadStream:setFlowing(value)
    local was = self.readableFlowing == true
    self.readableFlowing = value
    self._pipe:setFlowing(value == true)
    if was ~= (value == true) and self._options.onFlowing ~= nil then self._options.onFlowing(value == true) end
    self:_sync()
end

function ReadStream:pause()
    if self.readableFlowing ~= false then
        self:setFlowing(false)
        EventEmitter.emit(self, "pause")
    end
    return self
end

function ReadStream:resume()
    if self.readableFlowing ~= true then
        self:setFlowing(true)
        EventEmitter.emit(self, "resume")
    end
    return self
end

function ReadStream:isPaused() return self.readableFlowing == false end
--- A pipe has no modes: nothing to switch (a TTY's stream switches raw mode).
function ReadStream:setRawMode() return self end
function ReadStream:setEncoding() return self end

function ReadStream:ref()
    self._refd = true
    self:_sync()
    return self
end

function ReadStream:unref()
    self._refd = false
    self:_sync()
    return self
end

--- Wait until input is available and return it (on a TTY in cooked mode a line, in raw mode what was typed), or nil
--- at the end of input. Blocks the process.
function ReadStream:readSync()
    while true do
        local data = self._pipe:read()
        if data == nil then return nil end
        data = self:_decodeData(data)
        if data ~= "" then return data end
    end
end

--- What can be read now, keys as the terminal reported them, without waiting ("" for nothing, nil at the end).
function ReadStream:tryReadRawSync()
    return self._pipe:tryRead()
end

--- Whether a key's sequence may arrive in pieces (a virtual TTY, a pipe).
function ReadStream:mayArriveSplit() return self:_mayArriveSplit() end

--- Like readSync, but on a TTY keys as the terminal reported them (kitty sequences included).
function ReadStream:readRawSync()
    return self._pipe:read()
end

--- Drop what was written but not read yet.
function ReadStream:discard()
    while true do
        local data = self._pipe:tryRead()
        if data == nil or data == "" then return end
    end
end

--- Close the stream: nothing more is read, its listeners are removed (the pipe ends for the writer too).
function ReadStream:destroy()
    self:_dropStreamListeners()
    self._pipe:close()
    EventEmitter.emit(self, "close")
    return self
end

function ReadStream:_dropStreamListeners()
    for event in pairs(STREAM_EVENTS) do EventEmitter.removeAllListeners(self, event) end
    self:_sync()
end

local function wantsInput(self)
    for event in pairs(STREAM_EVENTS) do
        if EventEmitter.listenerCount(self, event) > 0 then return true end
    end
    return false
end

--- Subscribe to the pipe while there are stream listeners; a flowing, ref'd stream keeps the process alive.
function ReadStream:_sync()
    local want = wantsInput(self)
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
        if self._timer ~= nil then clearTimeout(self._timer) end
        self._timer = nil
    end
    if self._handle ~= nil then loop.handleRef(self._handle, self.readableFlowing ~= false and self._refd) end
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
        EventEmitter.emit(self, "end")
        if self:_endsAtEof() then
            self:_dropStreamListeners()
            EventEmitter.emit(self, "close")
        end
        return
    end
    if EventEmitter.listenerCount(self, "data") > 0 then
        local text = self:_decodeData(data)
        if text ~= "" then EventEmitter.emit(self, "data", text) end
    end
    local anyKeys = false
    for event in pairs(KEY_EVENTS) do
        if EventEmitter.listenerCount(self, event) > 0 then anyKeys = true end
    end
    if anyKeys then self:_deliverKeys(data) end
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
    if self._timer ~= nil then clearTimeout(self._timer) end
    self._timer = nil
    self:_dispatchKeys(decoder:feed(data, options(decoder.pending .. data)))
    if decoder:timesOut() then
        self._timer = setTimeout(function()
            self._timer = nil
            self:_dispatchKeys(decoder:flush(options(decoder.pending)))
        end, keys.SEQUENCE_TIMEOUT_MS)
        self._timer:unref()
    end
end

function ReadStream:_dispatchKeys(inputs)
    for _, input in ipairs(inputs) do EventEmitter.emit(self, input.type, input) end
end

local function listenersChanged(self, event)
    if STARTS_FLOW[event] and self.readableFlowing == nil then self:resume() end
    self:_sync()
    return self
end

function ReadStream:on(event, listener)
    EventEmitter.on(self, event, listener)
    return listenersChanged(self, event)
end

function ReadStream:once(event, listener)
    EventEmitter.once(self, event, listener)
    return listenersChanged(self, event)
end

function ReadStream:prependListener(event, listener)
    EventEmitter.prependListener(self, event, listener)
    return listenersChanged(self, event)
end

function ReadStream:prependOnceListener(event, listener)
    EventEmitter.prependOnceListener(self, event, listener)
    return listenersChanged(self, event)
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

ReadStream.addListener = ReadStream.on
ReadStream.removeListener = ReadStream.off

--- A TTY's input: raw mode, the keyboard protocol, and keys for "data" as a terminal traditionally sends them.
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

--- A terminal's input outlives its programs: destroy() drops this process's listeners, never the TTY's pipe.
function TtyReadStream:destroy()
    self:_dropStreamListeners()
    EventEmitter.emit(self, "close")
    return self
end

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

local Writable = class(EventEmitter, {
    writable = function(self) return not self._ended end,
    writableEnded = function(self) return self._ended end,
    writableCorked = function(self) return self._corks end,
})
M.Writable = Writable

local function newWritable(cls, fd, fields)
    fields.fd, fields.isTTY, fields._ended, fields._corks, fields._held = fd, fields.isTTY or false, false, 0, {}
    return setmetatable(fields, cls)
end

--- Report a failed write as an "error" event if anyone listens; else it is dropped.
function Writable:_failed(err)
    later(function()
        if EventEmitter.listenerCount(self, "error") > 0 then EventEmitter.emit(self, "error", err) end
    end)
end

function Writable:_needsDrain() return false end
function Writable:_endStream() end

--- Write a string. False: the reader is behind, wait for "drain" before writing more. `callback(err)` runs after.
function Writable:write(chunk, callback)
    local data = validateChunk(chunk)
    if self._ended then
        local err = errors.new("Error", "ERR_STREAM_WRITE_AFTER_END", "write after end", 2)
        later(callback, err)
        later(function() EventEmitter.emit(self, "error", err) end)
        return false
    end
    if self._corks > 0 then
        self._held[#self._held + 1] = data
        if callback ~= nil then later(callback) end
        return not self:_needsDrain()
    end
    self:_writeChunk(data)
    later(callback)
    return not self:_needsDrain()
end

--- Keep the following writes until uncork() (as many as cork() calls), then send them as one.
function Writable:cork()
    self._corks = self._corks + 1
end

function Writable:uncork()
    if self._corks == 0 then return end
    self._corks = self._corks - 1
    if self._corks == 0 then self:_flushHeld() end
end

function Writable:_flushHeld()
    if #self._held == 0 then return end
    local data = table.concat(self._held)
    self._held = {}
    self:_writeChunk(data)
end

--- End the stream (after writing `chunk`; JS's `end`, a keyword in Lua): "finish" and "close" follow, then
--- `callback`.
function Writable:close(chunk, callback)
    if type(chunk) == "function" then chunk, callback = nil, chunk end
    if self._ended then
        later(callback)
        return self
    end
    if chunk ~= nil then self:write(chunk) end
    self._corks = 0
    self:_flushHeld()
    self._ended = true
    self:_endStream()
    later(function()
        EventEmitter.emit(self, "finish")
        EventEmitter.emit(self, "close")
        if type(callback) == "function" then callback() end
    end)
    return self
end

function Writable:destroy() return self:close() end
--- A pipe or a file shows no colours (a TTY's stream answers for its TTY).
function Writable:hasColors() return false end

--- The writable end of a native pipe.
local PipeWriteStream = class(Writable)
M.PipeWriteStream = PipeWriteStream

function PipeWriteStream.new(pipe, fd)
    return newWritable(PipeWriteStream, fd or 1, { pipe = pipe, _drainArmed = false })
end

function PipeWriteStream:_writeChunk(data)
    local pipe = self.pipe
    -- A full pipe blocks the process until its reader caught up (Lua blocks everywhere, as readFileSync does).
    if pipe:isFull() and not pipe:isEnded() then pipe:waitDrain() end
    if pipe:write(data) then return end
    if not pipe:isEnded() then
        self:_failed(errors.new("Error", "ENOBUFS", "ENOBUFS: the pipe is full and its reader does not read"))
    elseif not self._endedHere and self.onBrokenPipe ~= nil then
        self.onBrokenPipe()
    end
end

function PipeWriteStream:_needsDrain()
    local pipe = self.pipe
    if not pipe:isFull() then return false end
    if not self._drainArmed and pipe:notifyDrain() then
        self._drainArmed = true
        local id = pipe:getId()
        local onDrain
        onDrain = function(drained)
            if drained ~= id then return end
            bus.off("pipe_drain", onDrain)
            self._drainArmed = false
            EventEmitter.emit(self, "drain")
        end
        bus.on("pipe_drain", onDrain)
    end
    return true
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
end

--- A TTY is not ended by its programs: close() writes `chunk` and calls `callback`.
function TtyWriteStream:close(chunk, callback)
    if type(chunk) == "function" then chunk, callback = nil, chunk end
    if chunk ~= nil then self:write(chunk) end
    later(callback)
    return self
end

--- Move the cursor to column `x` (from 1), and row `y` (from 1) if given.
function TtyWriteStream:cursorTo(x, y, callback)
    if type(y) == "function" then y, callback = nil, y end
    return self:write(CSI.cursorTo(x, y), callback)
end

function TtyWriteStream:moveCursor(dx, dy, callback)
    local data = CSI.moveCursor(dx, dy)
    if data == "" then
        later(callback)
        return true
    end
    return self:write(data, callback)
end

function TtyWriteStream:clearLine(dir, callback) return self:write(CSI.clearLine(dir), callback) end
function TtyWriteStream:clearScreenDown(callback) return self:write(CSI.clearScreenDown, callback) end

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

function TtyWriteStream:on(event, listener)
    if event == "resize" then return addResize(self, listener, false) end
    return EventEmitter.on(self, event, listener)
end

function TtyWriteStream:once(event, listener)
    if event == "resize" then return addResize(self, listener, true) end
    return EventEmitter.once(self, event, listener)
end

function TtyWriteStream:off(event, listener)
    if event ~= "resize" then return EventEmitter.off(self, event, listener) end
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
    if event ~= "resize" then EventEmitter.removeAllListeners(self, event) end
    return self
end

function TtyWriteStream:emit(event, ...)
    if event ~= "resize" then return EventEmitter.emit(self, event, ...) end
    local snapshot = { table.unpack(self._resize) }
    for _, entry in ipairs(snapshot) do entry.fn(self, ...) end
    return #snapshot > 0
end

function TtyWriteStream:listenerCount(event)
    if event == "resize" then return #self._resize end
    return EventEmitter.listenerCount(self, event)
end

TtyWriteStream.addListener = TtyWriteStream.on
TtyWriteStream.removeListener = TtyWriteStream.off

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
