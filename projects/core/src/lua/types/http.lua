-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta http

---HTTP requests (after LuaSocket's http.request, with lua-http's streams). `request` blocks the program until the
---response is there; `http/async` waits in the calling task.
---@class HttpModule
local http = {}

---A request: the URL and how to ask for it.
---@class HttpOptions
---@field url string The URL.
---@field method? string The method (default `GET`, or `POST` with a body).
---@field body? string The body, bytes as they are.
---@field headers? table<string, string|number> Request headers.
---@field timeout? number Seconds to wait for the response.
---@field redirect? boolean Follow redirects (default true).
---@field stream? boolean Give an `HttpResponse` to read from instead of the body.

---A response read as a stream (`stream = true`): io-file-like reads of its body.
---@class HttpResponse
---@field status integer The status code.
---@field statusText string The reason phrase.
---@field headers table<string, string> The headers, names lower case (a repeated name's values joined with `, `).
---@field rawheaders { [1]: string, [2]: string }[] Every header on its own, `{ name, value }` (name lower case) in the
---order received: a header sent several times (`Set-Cookie`) is several entries.
local HttpResponse = {}

---Read as `file:read` does: a count of bytes, `"l"` (a line without its end, the default), `"L"` (with it) or `"a"`
---(the rest). Nil at the end (`"a"` gives `""`).
---@param format? integer|"l"|"L"|"a"
---@return string|nil
function HttpResponse:read(format) end

---An iterator over the lines of the rest of the body (without their ends).
---@return fun(): string|nil
function HttpResponse:lines() end

---Close the response.
function HttpResponse:close() end

---Make a request and wait for its response: the body, the status code, the headers (names lower case), the reason
---phrase and every header on its own (`rawheaders`, as `HttpResponse`'s). An error status is a response too. A failure (network, timeout, HTTP turned off, a blocked address) gives
---nil and an error (`ERR_HTTP_REQUEST`, `ERR_HTTP_DISABLED`).
---@param request string|HttpOptions
---@return string|HttpResponse|nil body
---@return integer|table|nil status
---@return table<string, string>|nil headers
---@return string|nil statusText
---@return { [1]: string, [2]: string }[]|nil rawheaders
function http.request(request) end

---A `Content-Type` (or any MIME type) as the MIME Sniffing Standard parses it: its type, its subtype (lower case) and
---its parameters. An invalid one gives nil and an error (`ERR_INVALID_MIME_SYNTAX`).
---@param value string
---@return string|nil type
---@return string|table subtype
---@return table<string, string>|nil params
function http.parseContentType(value) end

return http
