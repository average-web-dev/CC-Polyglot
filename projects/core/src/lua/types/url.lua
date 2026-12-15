-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta url

---URLs as tables and back (after LuaSocket's socket.url), with the WHATWG URL Standard's parser that JavaScript's URL
---uses too. Lua's form of URL and URLSearchParams.
---@class UrlModule
local url = {}

---A URL's parts.
---@class UrlParts
---@field href string The whole URL, normalized.
---@field scheme string The scheme, lower-case, without `:`.
---@field user? string The user name, percent-encoded.
---@field password? string The password, percent-encoded.
---@field host? string The host: a name (in ASCII), an IPv4 address or an IPv6 address in brackets.
---@field port? integer The port; none for the scheme's default.
---@field path string The path (`/` for an http URL without one).
---@field query? string The query without `?` (`""` for a bare `?`).
---@field fragment? string The fragment without `#`.
---@field origin string `scheme://host[:port]` for http(s), ws(s) and ftp, else `"null"`.

---A URL's parts, resolved against `base` if given. A text that is no URL gives nil and an error (`ERR_INVALID_URL`).
---@param text string
---@param base? string
---@return UrlParts|nil parts
---@return table|nil err
function url.parse(text, base) end

---A URL from its parts (`href` and `origin` are ignored), with what each part may not hold percent-encoded. Parts
---that make no URL (an http URL without a host) give nil and an error (`ERR_INVALID_URL`).
---@param parts UrlParts|{ scheme: string, user?: string, password?: string, host?: string, port?: integer, path?: string, query?: string, fragment?: string }
---@return string|nil href
---@return table|nil err
function url.build(parts) end

---`relative` resolved against `base`; nil and an error (`ERR_INVALID_URL`) if either is no URL.
---@param base string
---@param relative string
---@return string|nil href
---@return table|nil err
function url.absolute(base, relative) end

---Every byte but letters, digits and `-_.!~*'()` as `%XX` (as JavaScript's encodeURIComponent).
---@param text string
---@return string
function url.escape(text) end

---`%XX` sequences decoded into their bytes; the rest stays.
---@param text string
---@return string
function url.unescape(text) end

---Query text (`a=1&b=2`, a leading `?` skipped, `+` a space) as names and values; a name given more than once has
---the list of its values, in order.
---@param text string
---@return table<string, string|string[]>
function url.parseQuery(text) end

---Query text from names and values (a list repeats the name), the names sorted.
---@param params table<string, string|number|boolean|(string|number|boolean)[]>
---@return string
function url.buildQuery(params) end

return url
