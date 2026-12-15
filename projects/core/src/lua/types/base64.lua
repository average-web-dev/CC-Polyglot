-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta base64

---Bytes as base64 text and back (Lua's form of atob / btoa, after lbase64 and basexx).
---@class Base64Module
local base64 = {}

---@class Base64Options
---@field url? boolean The base64url alphabet (`-` and `_` instead of `+` and `/`).
---@field padding? boolean Write the trailing `=` (default true; `encode` only).
---@field strict? boolean Require the padding and zero bits at the end (`decode` only).

---Encode a string's bytes as base64.
---@param bytes string
---@param options? Base64Options
---@return string
function base64.encode(bytes, options) end

---Decode base64 into bytes: whitespace is skipped and the padding is optional unless `strict`. Invalid text gives
---nil and an error (`ERR_INVALID_BASE64`).
---@param text string
---@param options? Base64Options
---@return string|nil bytes
---@return table|nil err
function base64.decode(text, options) end

return base64
