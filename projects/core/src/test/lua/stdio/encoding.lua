-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- base64, hex and iconv (20.L L6b): Lua's form of atob / btoa, Uint8Array's base64 / hex and TextDecoder /
-- TextEncoder. Expected failures give nil and an error object (L6 Q1), misuse raises. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local base64 = require("base64")
local hex = require("hex")
local iconv = require("iconv")

-- base64
eq(base64.encode(""), "")
eq(base64.encode("f"), "Zg==")
eq(base64.encode("foobar"), "Zm9vYmFy")
eq(base64.encode("\255\254\0"), "//4A", "bytes, not text")
eq(base64.encode("\255\254", { url = true }), "__4=")
eq(base64.encode("\255\254", { url = true, padding = false }), "__4")
eq(base64.decode("Zm9vYmFy"), "foobar")
eq(base64.decode("Zm9v YmE="), "fooba", "whitespace skipped")
eq(base64.decode("Zg"), "f", "padding optional")
eq(base64.decode("//4A"), "\255\254\0")
eq(base64.decode("__4", { url = true }), "\255\254")
local bytes, err = base64.decode("Zm9v!")
eq(bytes, nil)
eq(err.code, "ERR_INVALID_BASE64")
ok(type(err.message) == "string" and #err.message > 0)
bytes, err = base64.decode("Zg", { strict = true })
eq(bytes, nil, "strict wants the padding")
eq(err.code, "ERR_INVALID_BASE64")
eq(select(2, pcall(assert, base64.decode("!"))).code, "ERR_INVALID_BASE64", "assert raises the error object")
throws(base64.encode, "ERR_INVALID_ARG_TYPE", 5)
throws(base64.decode, "ERR_INVALID_ARG_TYPE", nil)

-- hex
eq(hex.encode("\0\1\171\255"), "0001abff")
eq(hex.decode("0001ABff"), "\0\1\171\255")
eq(hex.decode(""), "")
bytes, err = hex.decode("abc")
eq(bytes, nil)
eq(err.code, "ERR_INVALID_HEX")
eq(select(2, hex.decode("zz")).code, "ERR_INVALID_HEX")
throws(hex.encode, "ERR_INVALID_ARG_TYPE", {})

-- iconv: windows-1252 and ISO-8859-1 to UTF-8
eq(iconv.convert("caf\233 \128", "utf-8", "windows-1252"), "café €")
eq(iconv.convert("caf\233 \128", "UTF8", "ISO-8859-1"), "café \194\128", "latin1 maps every byte to itself")
eq(iconv.convert("café €", "cp1252", "utf-8"), "caf\233 \128")
eq(iconv.convert("café € ✓", "latin1", "utf-8"), "caf\233 ? ?", "what latin1 lacks is ?")

-- UTF-8 repaired, checked, streamed
eq(iconv.convert("a\255b", "utf-8", "utf-8"), "a\239\191\189b", "invalid bytes become U+FFFD")
local text
text, err = iconv.convert("a\255b", "utf-8", "utf-8", { fatal = true })
eq(text, nil)
eq(err.code, "ERR_ENCODING_INVALID_ENCODED_DATA")
eq(iconv.convert("\239\187\191hi", "utf-8", "utf-8"), "hi", "the BOM is dropped")
eq(iconv.convert("\239\187\191hi", "utf-8", "utf-8", { bom = "keep" }), "\239\187\191hi")

local cd = assert(iconv.new("utf-8", "utf-8"))
eq(cd.from, "utf-8")
eq(cd:iconv("caf\195"), "caf", "a sequence cut at the end waits for the next chunk")
eq(cd:iconv("\169!"), "é!")
eq(cd:iconv("\226\130"), "")
eq(cd:finish(), "\239\191\189", "the end of the stream completes it with U+FFFD")
eq(cd:iconv("ok"), "ok", "a new stream after finish")

local strict = assert(iconv.new("utf-8", "utf-8", { fatal = true }))
eq(strict:iconv("x\226\130"), "x")
text, err = strict:finish()
eq(text, nil)
eq(err.code, "ERR_ENCODING_INVALID_ENCODED_DATA")

local cp = assert(iconv.new("windows-1252", "utf-8"))
eq(cp:iconv("\226\130"), "")
eq(cp:iconv("\172"), "\128", "streamed into windows-1252")

-- unsupported conversions
local none
none, err = iconv.new("utf-16", "utf-8")
eq(none, nil)
eq(err.code, "ERR_ENCODING_NOT_SUPPORTED")
eq(select(2, iconv.new("latin1", "windows-1252")).code, "ERR_ENCODING_NOT_SUPPORTED", "one side must be UTF-8")
eq(select(2, iconv.convert("x", "utf-8", "ebcdic")).code, "ERR_ENCODING_NOT_SUPPORTED")
throws(iconv.new, "ERR_INVALID_ARG_TYPE", 1, "utf-8")
throws(cd.iconv, "ERR_INVALID_ARG_TYPE", cd, 5)
