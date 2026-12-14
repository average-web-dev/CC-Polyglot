-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- image (20.L L6h): the twin of src/test/ts/stdio/image.ts in Lua's form (paintutils / nft, positions from 1).

local prelude = require("/prelude")
local eq, throws = prelude.eq, prelude.throws
local fs = require("fs")
local image = require("image")
local tty = require("tty")
local term = require("term")
local TTY, CSI = tty.TTY, tty.CSI
local C = term.ColorIndex

-- Parsing
eq(image.blitDigit(C.WHITE), "0")
eq(image.blitDigit(C.BLACK), "f")
eq(image.blitDigit(C.RED), "e")
throws(image.blitDigit, "ERR_OUT_OF_RANGE", 16)
eq(image.parseImage("0e\n f\n"), { { C.WHITE, C.RED }, { false, C.BLACK } }, "spaces are transparent: false")
eq(image.parseImage("E\r\n"), { { C.RED } }, "upper case, CRLF")
eq(image.parseImage(""), {})
eq(image.parseNft("ab\31e\30" .. "5c\nd"), {
    { text = "abc", foreground = "00e", background = "ff5" },
    { text = "d", foreground = "0", background = "f" },
}, "colour bytes, and every line starts white on black")
fs.writeFileSync("/pic.nfp", "e e\n")
eq(image.loadImage("/pic.nfp"), { { C.RED, false, C.RED } })
fs.writeFileSync("/pic.nft", "\30bhi\n")
eq(image.loadNft("/pic.nft"), { { text = "hi", foreground = "00", background = "bb" } })
local missing, err = image.loadImage("/no-such.nfp")
eq(missing, nil, "a file that cannot be read: nil and the error")
eq(err.code, "ENOENT")

-- Drawing: blit runs at the right places, clipped, the cursor put back
local t = TTY.new(6, 3)
local screen = term.Term.new(t)
screen:setCursorPos({ x = 2, y = 2 })
t:readOutput()
local back = CSI.cursorTo(2, 2)
local function at(x, y) return CSI.cursorTo(x, y) end
local function red(n) return CSI.blit((" "):rep(n), ("e"):rep(n), ("e"):rep(n)) end

image.drawPixel(screen, 3, 1, C.RED)
eq(t:readOutput(), at(3, 1) .. red(1) .. back)
eq(screen:getCursorPos(), { x = 2, y = 2 }, "the cursor is put back")
image.drawFilledBox(screen, 5, 3, 4, 2, C.RED)
eq(t:readOutput(), at(4, 2) .. red(2) .. at(4, 3) .. red(2) .. back, "corners in any order")
image.drawBox(screen, 1, 1, 3, 3, C.RED)
eq(t:readOutput(), at(1, 1) .. red(3) .. at(1, 2) .. red(1) .. at(3, 2) .. red(1) .. at(1, 3) .. red(3) .. back)
image.drawLine(screen, 1, 1, 3, 2, C.RED)
eq(t:readOutput(), at(1, 1) .. red(1) .. at(2, 2) .. red(1) .. at(3, 2) .. red(1) .. back, "Bresenham")
image.drawFilledBox(screen, -1, 0, 11, 1, C.RED)
eq(t:readOutput(), at(1, 1) .. red(6) .. back, "clipped to the Term")
image.drawImage(screen, image.parseImage("e ee\n"), 2, 3)
eq(t:readOutput(), at(2, 3) .. red(1) .. at(4, 3) .. red(2) .. back, "transparent pixels are skipped")
image.drawImage(screen, { { C.RED, nil, C.RED } }, 1, 1)
eq(t:readOutput(), at(1, 1) .. red(1) .. at(3, 1) .. red(1) .. back, "nil is transparent too")
image.drawImage(screen, image.parseNft("\31" .. "1ab"), 5, 1)
eq(t:readOutput(), at(5, 1) .. CSI.blit("ab", "11", "ff") .. back, "text images as blit rows")
throws(image.drawPixel, "ERR_INVALID_ARG_TYPE", {}, 1, 1, C.RED)
throws(image.drawPixel, "ERR_INVALID_ARG_TYPE", screen, "a", 1, C.RED)
throws(image.drawPixel, "ERR_OUT_OF_RANGE", screen, 1, 1, 16)
