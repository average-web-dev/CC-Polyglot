-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta json

---JSON for Lua, with lua-cjson's API (JavaScript has its built-in `JSON`): strict RFC 8259, the output as
---JSON.stringify writes it, with the keys sorted.
---@class JsonModule
---@field null table JSON's null: what `decode` gives for it (never nil, so arrays keep their length) and `encode` writes as null.
---@field empty_array table An empty array: `encode` writes `[]` for it (an empty table is `{}`).
---@field array_mt table The metatable that marks a table as an array, also when empty; `decode` gives every array it.
local json = {}

---@class JsonEncodeOptions
---@field indent? integer|string Spaces to indent by (at most 10), or the text to indent with: JSON.stringify's `space`.

---The error of `decode` (`ERR_JSON_PARSE`, a SyntaxError) or `encode` (`ERR_JSON_CYCLE`, `ERR_JSON_ENCODE`, TypeErrors).
---@class JsonError
---@field name string "SyntaxError" or "TypeError".
---@field code string
---@field message string
---@field position? integer The byte of the text where it stopped being JSON, from 1 (decode only).
---@field line? integer Its line, from 1.
---@field column? integer Its column, in characters from 1.
---@field traceback string Where it was raised.

---Parse JSON text: objects become tables, arrays tables with `json.array_mt`, null `json.null`.
---@param text string
---@return any
function json.decode(text) end

---Write a value as JSON text: tables keyed 1..n (or with `json.array_mt`) as arrays, other tables as objects with
---their keys sorted (number keys as strings), numbers as JavaScript writes them.
---@param value any
---@param options? JsonEncodeOptions
---@return string
function json.encode(value, options) end

return json
