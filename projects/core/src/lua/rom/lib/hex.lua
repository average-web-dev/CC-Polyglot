-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `hex`: bytes as hexadecimal text and back (20.L L6, after basexx's to_hex / from_hex), Lua's form of Uint8Array's
--- toHex / fromHex. The work is Java's (internal/codec).

local codec = require("internal/codec")
local validators = require("internal/validators")

local hex = {}

--- A string's bytes as lower-case hexadecimal.
function hex.encode(bytes)
    validators.validateString(bytes, "bytes")
    return codec.hexEncode(bytes)
end

--- Hexadecimal of either case as bytes, or nil and an error (`ERR_INVALID_HEX`: an odd length or a non-hex digit).
function hex.decode(text)
    validators.validateString(text, "text")
    local ok, result = pcall(codec.hexDecode, text)
    if not ok then return nil, result end
    return result
end

return hex
