-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The tty module (streams over native TTYs) on virtual TTYs: the twin of the first part of stdio/tty.ts, in Lua's
-- form (L7 B2: the streams are Lua files). Positions count from 1 (Q25).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local tty = require("tty")
local async = require("async")
local CSI, TTY, InputType, MouseAction, MouseButton = tty.CSI, tty.TTY, tty.InputType, tty.MouseAction, tty.MouseButton

local function tick() async.sleep(1) end

eq(tty.isatty(5), false)
eq(getmetatable(process.stdout) ~= nil, true, "process.stdout is a stream")
eq(type(process.stdout.write), "function")
eq(process.stdin.fd, 0)
eq(process.stdout.fd, 1)
eq(process.stderr.fd, 2)
eq(tty.isatty(1), process.stdout.isTTY)
eq({ io.type(process.stdin), io.type(process.stdout) }, { "file", "file" }, "the standard streams are files")
eq({ io.stdin, io.stdout, io.stderr }, { process.stdin, process.stdout, process.stderr })
eq({ io.input(), io.output() }, { process.stdin, process.stdout }, "the default files")

-- ── A virtual TTY: what a program writes is read by whoever holds it ──────────────────────────────────────────────

local t = TTY.new(10, 3)
eq({ t.columns, t.rows }, { 10, 3 })
eq(t.stdout.columns, 10)
eq(t:cursorColumn(), nil, "a virtual TTY is not shown anywhere")
t.stdout:write("hello")
t.stderr:write("oops")
eq(t:readOutput(), "hello")
eq(t:readErrorOutput(), "oops")
t.stdout:write(42)
eq(t:readOutput(), "42", "a number is written as text")
local wrongArg = throws(function() t.stdout:write("a", {}) end)
ok(string.find(wrongArg, "bad argument #2 to 'write' (string expected, got table)", 1, true), "as file:write says")
eq(t.stdout:write("a", 1.5, "\n"), t.stdout, "write gives the stream, for more calls")
eq(t:readOutput(), "a1.5\n")
eq(t.stdout:getWindowSize(), { 10, 3 })
eq(t.stdout:hasColors(), true)
eq(t.stdout:getPaletteColor(0), nil, "a virtual TTY has no palette")

-- setvbuf: "full" keeps writes until flush, "line" until a newline, "no" (the default) sends each at once.
do
    eq(t.stdout:setvbuf("full"), true)
    t.stdout:write("a"):write("b")
    eq(t.handle:getStdout():tryRead(), "", "kept")
    eq(t.stdout:flush(), true)
    eq(t:readOutput(), "ab")
    t.stdout:setvbuf("line")
    t.stdout:write("c")
    eq(t.handle:getStdout():tryRead(), "", "kept until the line ends")
    t.stdout:write("d\n")
    eq(t:readOutput(), "cd\n")
    t.stdout:setvbuf("no")
    throws(function() t.stdout:setvbuf("some") end, "ERR_INVALID_ARG_VALUE")
    local _, seekErr = t.stdout:seek("set")
    eq(seekErr.code, "ESPIPE", "a stream has no position")
    eq(t.stdout:close(), true)
    eq(io.type(t.stdout), "file", "a TTY is not ended by its programs")
end

-- Positions from 1: the escape sequences say the same as JS's for the same place.
t.stdout:cursorTo(1, 1)
eq(t:readOutput(), "\27[1;1H")
t.stdout:cursorTo(3)
eq(t:readOutput(), "\27[3G")
t.stdout:moveCursor(-2, 1)
eq(t:readOutput(), "\27[2D\27[1B")
eq(CSI.scrollRegion(1, 3), "\27[1;3r")
eq(CSI.cursorTo(5, 2), "\27[2;5H")

-- "resize" fires when the TTY changes its size, only on the streams of that TTY.
do
    local other = TTY.new(5, 2)
    local otherResized = 0
    other.stdout:on("resize", function() otherResized = otherResized + 1 end)
    local seen
    t.stdout:once("resize", function(stream) seen = stream.columns end)
    eq(t.stdout:listenerCount("resize"), 1)
    t:setSize(20, 4)
    eq(t.columns, 20)
    tick()
    eq(seen, 20)
    eq(t.stdout:listenerCount("resize"), 0, "once removes itself")
    eq(otherResized, 0, "other TTYs do not see it")
    other.stdout:removeAllListeners("resize")
    throws(function() t.stdout:on("drain", function() end) end, "ERR_INVALID_ARG_VALUE", "a writer only has resize")
end

-- Typing into it passes the line discipline: cooked mode echoes and delivers whole lines, read takes them.
t:input("ab\127c\r")
eq(t.stdin:read(), "ac", "a line, without its newline")
eq(t:readOutput(), "ab\8 \8c\n", "echo")
t:input("12 x\r")
eq({ t.stdin:read("n", "L") }, { 12, " x\n" })
t:input("xyz\r\4")
eq({ t.stdin:read(2, "a") }, { "xy", "z\n" }, "a count, then the rest up to Ctrl+D")
t:input("one\rtwo\r\4")
local got = {}
for line in t.stdin:lines() do got[#got + 1] = line end
eq(got, { "one", "two" })
t:input("again\r")
eq(t.stdin:read(), "again", "a TTY stays usable after the end of input")

-- A read waits in the calling task: the process's other tasks go on meanwhile.
do
    local order = {}
    local reader = async.run(function()
        local line = t.stdin:read("L")
        order[#order + 1] = "read " .. line
    end)
    tick()
    order[#order + 1] = "other task"
    t:input("later\r")
    async.await(reader)
    eq(order, { "other task", "read later\n" })
end

-- Raw mode passes keys through; "keydown" decodes them, mouse reports from 1. A key listener puts the stream in
-- event mode, where read is a misuse.
local keys = {}
t:setRawMode(true)
eq(t.isRaw, true)
eq(t.stdin.isRaw, true)
t.stdin:on("keydown", function(key) keys[#keys + 1] = (key.ctrlKey and "C-" or "") .. key.code end)
throws(function() t.stdin:read() end, "ERR_INVALID_STATE")
throws(function() t.stdin:on("data", function() end) end, "ERR_INVALID_ARG_VALUE", "no data events: read")
t:input("\27[A\3x\27[<0;3;4M")
tick()
eq(keys, { "ArrowUp", "C-KeyC", "KeyX" }, "mouse reports are not keys")
t.stdin:removeAllListeners("keydown")

local inputs = {}
t.stdin:on("mouse", function(m) inputs[#inputs + 1] = "mouse " .. m.action .. " " .. m.x .. "," .. m.y end)
t.stdin:on("paste", function(p) inputs[#inputs + 1] = "paste " .. p.text end)
t.stdin:on("keydown", function(k) inputs[#inputs + 1] = "key " .. k.code end)
t:input("a\27[<0;3;4M\27[200~hi\27[201~b")
tick()
eq(inputs, { "key KeyA", "mouse press 3,4", "paste hi", "key KeyB" }, "column 3, row 4: from 1 as the report")
t.stdin:removeAllListeners()
eq(t.stdin:listenerCount("keydown"), 0)

-- Out of event mode read works again: keys as a terminal traditionally sends them.
t:input("\27[98u\27[98;1:3u")
eq(t.stdin:read(1), "b", "the release is not text")
throws(function() t.stdin:setKeyboardProtocol("vt") end, "ERR_INVALID_ARG_VALUE")
t.stdin:setKeyboardProtocol("legacy")
eq(t.stdin:getKeyboardProtocol(), "legacy")
t:setRawMode(false)
eq(t.stdin:isMousePixels(), false, "a virtual TTY reports cells")

-- ── decodeInput: the other direction of CSI ──────────────────────────────────────────────────────────────────

local decoded = tty.decodeInput("a\27[A\27[<4;3;2M\27[<0;3;2m\27[<65;1;1M\27[M#!!")
local types = {}
for i, input in ipairs(decoded) do types[i] = input.type end
eq(types, { InputType.KEY_DOWN, InputType.KEY_DOWN, InputType.MOUSE, InputType.MOUSE, InputType.MOUSE, InputType.MOUSE })
local plain, up, press, release, wheel, x10 = table.unpack(decoded)
eq({ plain.key, plain.code, plain.sequence }, { "a", tty.Key.KEY_A, "a" })
eq({ up.key, up.code }, { "ArrowUp", tty.Key.ARROW_UP })
eq({ press.action, press.button, press.x, press.y, press.shiftKey }, { MouseAction.PRESS, MouseButton.LEFT, 3, 2, true },
    "Shift+click at column 3, row 2")
eq({ release.action, release.button }, { MouseAction.RELEASE, MouseButton.LEFT })
eq({ wheel.action, wheel.button, wheel.direction }, { MouseAction.SCROLL, nil, 1 })
eq({ x10.action, x10.button, x10.x, x10.y }, { MouseAction.RELEASE, nil, 1, 1 }, "an X10 release names no button")
local pixel = tty.decodeInput("\27[<0;14;23M", { mousePixels = true })[1]
eq({ pixel.x, pixel.y, pixel.pixels }, { 14, 23, true }, "pixels from 1 too")
eq(tty.decodeInput(""), {})

-- ── CSI ──────────────────────────────────────────────────────────────────────────────────────────────────────

eq(CSI.mouse(true), "\27[?1002;1006h")
eq(CSI.mouse(true, { pixels = true, move = true }), "\27[?1003;1006;1016h")
eq(CSI.mouse(false), "\27[?1002;1003;1006;1016l")
eq(CSI.bracketedPaste(true), "\27[?2004h")
eq(CSI.alternateScreen(false), "\27[?1049l")
eq(CSI.color(15, 0), "\27[38;5;15;48;5;0m")
throws(function() CSI.color(16) end, "ERR_OUT_OF_RANGE")
eq(CSI.sgr(1, 31), "\27[1;31m")
eq(CSI.setPaletteColor(1, { r = 255, g = 0, b = 0, a = 0.5 }), "\27]4;1;rgb:7f/00/00\27\\", "taken over black")
eq(CSI.resetPalette(), "\27]104\27\\")
eq(CSI.pushKeyboardFlags(tty.KeyboardFlag.DISAMBIGUATE + tty.KeyboardFlag.REPORT_EVENT_TYPES), "\27[>3u")
eq(CSI.popKeyboardFlags(2), "\27[<2u")
eq(CSI.clearLine(0), "\27[2K")
eq(CSI.scroll(-2), "\27[2T")

-- ── Pipes: a pipe's write stream and read stream ─────────────────────────────────────────────────────────────

do
    local stream = require("internal/stream")
    local createPipe = require("internal/pty").createPipe
    local pipe = createPipe()
    local readable, writable = stream.ReadStream.new(pipe), stream.PipeWriteStream.new(pipe)
    writable:setvbuf("full")
    writable:write("x"):write("y\nz")
    eq(pipe:getBuffered(), 0, "kept until flushed")
    eq(writable:close(), true)
    eq(io.type(writable), "closed file")
    ok(string.find(throws(function() writable:write("w") end), "attempt to use a closed file", 1, true))
    eq({ readable:read("L", "a") }, { "xy\n", "z" }, "the writes, then the end")
    eq(readable:read(), nil, "the end of input")
    eq(readable:read("a"), "", "as Lua's: all of nothing")

    -- A reader that closed: the writer gets EPIPE.
    pipe = createPipe()
    local closedReader, orphan = stream.ReadStream.new(pipe), stream.PipeWriteStream.new(pipe)
    eq(closedReader:close(), true)
    local written, err = orphan:write("lost")
    eq({ written, err.code }, { nil, "EPIPE" })

    -- A full pipe holds a write back in its task until the reader caught up.
    pipe = createPipe()
    local slow, fast = stream.ReadStream.new(pipe), stream.PipeWriteStream.new(pipe)
    local capacity = pipe:getCapacity()
    fast:write(string.rep("a", capacity))
    eq(pipe:isFull(), true)
    local order = {}
    local writer = async.run(function()
        fast:write("b")
        order[#order + 1] = "written"
    end)
    tick()
    order[#order + 1] = "reading"
    eq(#slow:read(capacity), capacity)
    async.await(writer)
    eq(order, { "reading", "written" })
    eq(slow:read(1), "b")

    -- Two tasks over one pipe: a write of more than the pipe holds (beyond its overflow too) waits in its task while
    -- the other task reads, instead of parking the process or failing.
    pipe = createPipe()
    local source, sink = stream.ReadStream.new(pipe), stream.PipeWriteStream.new(pipe)
    local big = string.rep("0123456789", pipe:getCapacity())
    local producer = async.run(function()
        eq(sink:write(big), sink)
        eq(sink:close(), true)
    end)
    local consumer = async.run(function() return source:read("a") end)
    async.await(producer)
    eq(async.await(consumer) == big, true, "everything, in order")
end

print("tty ok")
