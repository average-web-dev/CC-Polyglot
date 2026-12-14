-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `base64`: Lua's form of JS's atob / btoa and Uint8Array's base64 (20.L L6), after lbase64 and basexx (`encode` /
--- `decode`). The work is Java's (internal/codec).

local codec = require("internal/codec")
local validators = require("internal/validators")

local base64 = {}

local function alphabet(options)
    if options ~= nil and options.url then return "base64url" end
    return "base64"
end

--- Encode a string's bytes as base64 (`{ url = true }`: base64url; `{ padding = false }`: without the `=`).
function base64.encode(bytes, options)
    validators.validateString(bytes, "bytes")
    if options ~= nil then validators.validateTable(options, "options") end
    return codec.base64Encode(bytes, { alphabet = alphabet(options), omitPadding = options ~= nil and options.padding == false })
end

--- Decode base64 (whitespace skipped, padding optional; `{ strict = true }`: padding and the last bits checked) into
--- the bytes as a string, or nil and an error (`ERR_INVALID_BASE64`).
function base64.decode(text, options)
    validators.validateString(text, "text")
    if options ~= nil then validators.validateTable(options, "options") end
    local handling = options ~= nil and options.strict and "strict" or "loose"
    local ok, result = pcall(codec.base64Decode, text, { alphabet = alphabet(options), lastChunkHandling = handling })
    if not ok then return nil, result end
    return result
end

return base64
