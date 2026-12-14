-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta iconv

---Converting text between encodings (after lua-iconv): UTF-8 from and to ISO-8859-1 (`latin1`) and windows-1252
---(`cp1252`), and checking or repairing UTF-8 that arrives in chunks. Lua's form of TextDecoder / TextEncoder.
---@class IconvModule
local iconv = {}

---@class IconvOptions
---@field fatal? boolean Invalid UTF-8 gives nil and an error instead of U+FFFD.
---@field bom? "keep"|"drop" Keep a leading UTF-8 byte order mark (default: drop it).

---A converter of one stream: what a chunk cut inside a UTF-8 sequence leaves is completed by the next.
---@class IconvConverter
---@field to string The encoding it converts to: "utf-8", "latin1" or "windows-1252".
---@field from string The encoding it converts from.
---@field fatal boolean
local IconvConverter = {}

---Convert the next chunk. Invalid UTF-8 gives nil and an error (`ERR_ENCODING_INVALID_ENCODED_DATA`) when the
---converter is fatal; otherwise it becomes U+FFFD (`?` in ISO-8859-1 and windows-1252, as do characters they lack).
---@param bytes string
---@return string|nil text
---@return table|nil err
function IconvConverter:iconv(bytes) end

---End the stream: what an incomplete UTF-8 sequence at its end gives. The converter starts a new stream afterwards.
---@return string|nil text
---@return table|nil err
function IconvConverter:finish() end

---A converter from `from` to `to`, one of them (or both) UTF-8; names are case-insensitive (`utf-8` / `utf8`,
---`iso-8859-1` / `latin1`, `windows-1252` / `cp1252`). Another pair gives nil and an error
---(`ERR_ENCODING_NOT_SUPPORTED`).
---@param to string
---@param from string
---@param options? IconvOptions
---@return IconvConverter|nil cd
---@return table|nil err
function iconv.new(to, from, options) end

---Convert a whole string: a converter's `iconv` and `finish` at once.
---@param text string
---@param to string
---@param from string
---@param options? IconvOptions
---@return string|nil text
---@return table|nil err
function iconv.convert(text, to, from, options) end

return iconv
