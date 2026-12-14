-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta hex

---Bytes as hexadecimal text and back (after basexx's to_hex / from_hex).
---@class HexModule
local hex = {}

---A string's bytes as lower-case hexadecimal.
---@param bytes string
---@return string
function hex.encode(bytes) end

---Hexadecimal of either case as bytes. An odd length or a character that is not a hex digit gives nil and an error
---(`ERR_INVALID_HEX`).
---@param text string
---@return string|nil bytes
---@return table|nil err
function hex.decode(text) end

return hex
