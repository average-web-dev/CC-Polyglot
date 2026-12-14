-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Term on virtual TTYs: the twin of the Term part of stdio/tty.ts. Positions count from 1 (Q25).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local tty = require("tty")
local termModule = require("term")
local Term, ColorIndex, Key, InputType, MouseAction, MouseButton =
    termModule.Term, termModule.ColorIndex, termModule.Key, termModule.InputType, termModule.MouseAction,
    termModule.MouseButton
local CSI, TTY = tty.CSI, tty.TTY

local v = TTY.new(5, 3)
local term = Term.new(v)
eq(term.tty, v)
eq(term:getSize(), { width = 5, height = 3 })
eq(term:getCursorPos(), { x = 1, y = 1 }, "the top left")

term:write("ab")
eq(v:readOutput(), "ab", "default colours: plain text")
eq(term:getCursorPos(), { x = 3, y = 1 })

term:write("cdefg")
eq(v:readOutput(), "cde", "write cuts off at the width")
eq(term:getCursorPos(), { x = 8, y = 1 }, "the cursor moves past the edge")
term:setCursorPos({ x = 1, y = 1 })
eq(v:readOutput(), "\27[1;1H")
term:print("abcdefg")
eq(v:readOutput(), "abcde\r\nfg\r\n", "print wraps at the width")
eq(term:getCursorPos(), { x = 1, y = 3 })
term:setCursorPos({ x = 3, y = 2 })
v:readOutput()

term:setTextColor(ColorIndex.RED)
term:setBackgroundColor(ColorIndex.BROWN)
term:write("x")
eq(v:readOutput(), "\27[38;5;1;48;5;3mx\27[0m", "colours apply to this write only")
eq(term:getTextColor(), 1)
eq(term:getBackgroundColor(), 3)
throws(function() term:setTextColor(16) end, "ERR_OUT_OF_RANGE")
throws(function() term:setTextColor("red") end, "ERR_INVALID_ARG_TYPE")
term:setTextColor(ColorIndex.WHITE)
term:setBackgroundColor(ColorIndex.BLACK)
eq(ColorIndex.GREY, ColorIndex.GRAY, "British spellings")

-- The palette: OSC 4, read back from the device.
term:setPaletteColor(ColorIndex.BLUE, { r = 0x87, g = 0xce, b = 0xeb })
term:setPaletteColor(ColorIndex.RED, { r = 255, g = 0, b = 0, a = 0.5 })
eq(v:readOutput(), "\27]4;4;rgb:87/ce/eb\27\\\27]4;1;rgb:7f/00/00\27\\", "translucent: taken over black")
term:resetPalette(4)
term:resetPalette()
eq(v:readOutput(), "\27]104;4\27\\\27]104\27\\")
eq(term:getPaletteColor(4), nil, "a virtual TTY has no device")
throws(function() term:setPaletteColor(16, { r = 0, g = 0, b = 0 }) end, "ERR_OUT_OF_RANGE")
term:setPaletteColor(1, "#ff0000")
eq(v:readOutput(), "\27]4;1;rgb:ff/00/00\27\\", "anything color.from takes")
throws(function() term:setPaletteColor(1, "#ff00f") end, "ERR_INVALID_ARG_VALUE")
throws(function() term:setPaletteColor(1, true) end, "ERR_INVALID_ARG_TYPE")
-- On the screen (process.stdout when the test runs on a console): what the device shows.
local screenTerm = Term.new()
if process.stdout.isTTY then
    local blue = screenTerm:getPaletteColor(ColorIndex.BLUE)
    eq({ blue.r, blue.g, blue.b }, { 0x33, 0x66, 0xcc }, "the default")
    ok(require("color").isColor(blue), "a color")
    screenTerm:setPaletteColor(ColorIndex.BLUE, { r = 1, g = 2, b = 3 })
    blue = screenTerm:getPaletteColor(ColorIndex.BLUE)
    eq({ blue.r, blue.g, blue.b }, { 1, 2, 3 })
    screenTerm:resetPalette()
else
    eq(screenTerm:getPaletteColor(ColorIndex.BLUE), nil, "a pipe or a file has no palette")
end

term:setCursorPos({ x = 1, y = 3 })
term:blit("hi", "0e", "ff")
eq(v:readOutput(), "\27[3;1H\27Pcc-blit;0e;ff;hi\27\\")
eq(term:getCursorPos(), { x = 3, y = 3 })
throws(function() term:blit("a", "00", "f") end, "ERR_INVALID_ARG_VALUE")
throws(function() term:blit("a", "g", "f") end, "ERR_INVALID_ARG_VALUE")

term:clear()
term:clearLine()
term:scroll(1)
eq(v:readOutput(), "\27[2J\27[2K\27[1S")

term:setSize(3, 2)
eq(term:getSize(), { width = 3, height = 2 })
throws(function() term:setSize(0, 2) end, "ERR_OUT_OF_RANGE")

term:setCursorBlink(true)
eq(term:getCursorBlink(), true)
eq(v:readOutput(), "\27[?25h")

-- Input: keys, characters and lines; mouse reports are dropped by the text readers.
v:setRawMode(true)
v:input("\27[<0;1;1Mq\27[Bz")
eq(term:readKey().key, "q")
eq(term:readKey().code, Key.ARROW_DOWN)
eq(term:readChar(), "z")
v:input("\27[<2;5;4Mk\27[<0;1;1Mw")
local click = term:readInput()
eq({ click.type, click.action, click.button, click.x, click.y }, { InputType.MOUSE, MouseAction.PRESS, MouseButton.RIGHT, 5, 4 },
    "the report's column 5, row 4: from 1")
eq(term:readInput().type, InputType.KEY_DOWN)
eq(term:readChar(), "w")
v:setRawMode(false)
v:input("first\rsecond\r")
eq(term:readLine(), "first")
eq(term:readLine(), "second")

-- ── tabulate / page ──────────────────────────────────────────────────────────────────────────────────────────

local tab = TTY.new(20, 4)
local tabTerm = Term.new(tab)
tabTerm:tabulate({ "a", "bb", "ccc", "dddd", "e" }, ColorIndex.LIME, { "x" })
eq(tab:readOutput(), "a    bb   ccc  dddd\r\ne\r\n" .. CSI.color(ColorIndex.LIME, ColorIndex.BLACK) .. "x\r\n" .. CSI.reset)
eq(tabTerm:getTextColor(), ColorIndex.WHITE, "the text colour is restored")
throws(function() tabTerm:tabulate("x") end, "ERR_INVALID_ARG_TYPE")

local function plain(text) return (text:gsub("\27%[[%d;?]*[%a]", "")) end
local pager = TTY.new(10, 3)
local pagerTerm = Term.new(pager)
pager.stdin:setRawMode(true)
pager:input(" ")
eq(pagerTerm:page("one\ntwo\nthree"), true)
local paged = plain(pager:readOutput())
ok(paged:find("one\r\ntwo\r\nPress any ", 1, true) ~= nil, paged)
ok(paged:sub(-7) == "three\r\n", paged)
pager:input("q")
eq(pagerTerm:page("1\n2\n3\n4"), false, "q stops")
ok(plain(pager:readOutput()):find("3", 1, true) == nil, "nothing after q")
eq(pager.stdin.isRaw, true, "raw mode stays as it was")

-- A lone ESC on a virtual TTY is the Escape key after the wait.
local escTty = TTY.new(10, 3)
escTty:setRawMode(true)
escTty:input("\27")
eq(Term.new(escTty):readKey().code, Key.ESCAPE)

print("term ok")
