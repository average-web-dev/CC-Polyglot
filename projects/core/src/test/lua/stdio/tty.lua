-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The tty module (streams over native TTYs) on virtual TTYs: the twin of the first part of stdio/tty.ts. Positions
-- count from 1 (Q25).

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
throws(function() t.stdout:write({}) end, "ERR_INVALID_ARG_TYPE")
eq(t.stdout:getWindowSize(), { 10, 3 })
eq(t.stdout:hasColors(), true)
eq(t.stdout:getPaletteColor(0), nil, "a virtual TTY has no palette")

-- cork / uncork: kept writes go out as one native write; their callbacks run later.
do
    local called = {}
    t.stdout:cork()
    t.stdout:cork()
    eq(t.stdout.writableCorked, 2)
    t.stdout:write("a", function() called[#called + 1] = "a" end)
    t.stdout:write("b")
    t.stdout:uncork()
    eq(t.handle:getStdout():tryRead(), "", "still corked once")
    t.stdout:uncork()
    eq(t.stdout.writableCorked, 0)
    eq(t:readOutput(), "ab")
    eq(#called, 0, "the callback runs later")
    tick()
    eq(called, { "a" })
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
end

-- Typing into it passes the line discipline: cooked mode echoes and delivers whole lines.
local lines, ended = {}, {}
local function onData(d) lines[#lines + 1] = d end
t.stdin:on("data", onData)
t.stdin:on("end", function() ended[#ended + 1] = true end)
eq(t.stdin.readableFlowing, true, "a data listener starts the flow")
t:input("ab\127c\r")
tick()
eq(lines, { "ac\n" })
eq(t:readOutput(), "ab\8 \8c\n", "echo")

-- Paused, input stays in the TTY until the stream flows again.
t.stdin:pause()
t:input("later\r")
tick()
eq(#lines, 1, "nothing delivered while paused")
t.stdin:resume()
tick()
eq(lines, { "ac\n", "later\n" })

t:input("\4")
tick()
eq(ended, { true }, "Ctrl+D on an empty line ends the input")
t.stdin:removeAllListeners("end")

-- Raw mode passes keys through; "keydown" decodes them, mouse reports from 1.
local keys = {}
t:setRawMode(true)
eq(t.isRaw, true)
eq(t.stdin.isRaw, true)
t.stdin:off("data", onData)
t.stdin:on("keydown", function(key) keys[#keys + 1] = (key.ctrlKey and "C-" or "") .. key.code end)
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

-- readSync takes what was typed (paused, so the input stays in the TTY).
t.stdin:pause()
t:input("\27[98u\27[98;1:3u")
eq(t.stdin:readSync(), "b", "keys as a terminal traditionally sends them")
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
    local pipe = require("internal/pty").createPipe()
    local readable, writable = stream.ReadStream.new(pipe), stream.PipeWriteStream.new(pipe)
    local chunks, closed = {}, false
    readable:on("data", function(chunk) chunks[#chunks + 1] = chunk end)
    readable:on("close", function() closed = true end)
    writable:cork()
    writable:write("x")
    writable:write("y")
    local finished = false
    writable:close(function() finished = true end)
    eq(writable.writable, false)
    tick()
    tick()
    eq(table.concat(chunks, "|"), "xy", "one write when the pipe ends")
    ok(closed, "the reader closes at the end of input")
    ok(finished, "close calls back")
    local failed
    writable:on("error", function(err) failed = err.code end)
    eq(writable:write("z"), false, "write after the end")
    tick()
    eq(failed, "ERR_STREAM_WRITE_AFTER_END")
end

print("tty ok")
