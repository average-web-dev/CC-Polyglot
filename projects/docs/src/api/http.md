---
module: http
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# http

HTTP requests, in Lua only: JavaScript has the global `fetch`. The module follows LuaSocket's `http.request`, with
lua-http's streams for reading a body in parts. `http.request` blocks the program until the response is there;
`http/async` has the same functions and waits in the calling task instead, so the program's other tasks run
meanwhile, and closing the task aborts its request. Requests are subject to the server's HTTP rules, as `fetch` is.

## request {#request}

Make a request and wait for its response. The request is a URL or an [`HttpOptions`](#HttpOptions) table. The
results are the body (bytes as they are), the status code, the headers (names lower case, the values of a repeated
name joined with `, `) and the reason phrase. An error status such as 404 is a response, not a failure. A failure (no
connection, a timeout, a blocked address) gives `nil` and an error (`ERR_HTTP_REQUEST`), and with HTTP turned off on
the server `ERR_HTTP_DISABLED`. With `stream = true` the first result is an [`HttpResponse`](#HttpResponse) to read
the body from.

## parseContentType {#parseContentType}

A `Content-Type` (or any MIME type) as the MIME Sniffing Standard parses it: its type and subtype (lower case) and a
table of its parameters (names lower case; invalid ones are skipped). One whose type or subtype is invalid gives `nil`
and an error (`ERR_INVALID_MIME_SYNTAX`).

## HttpOptions {#HttpOptions}

A request.

- `url` (text): the URL.
- `method` (text, optional): the method; `GET` by default, `POST` with a body.
- `body` (text, optional): the body, bytes as they are.
- `headers` (table, optional): request headers, names to values (text or numbers).
- `timeout` (number, optional): seconds to wait for the response.
- `redirect` (boolean, optional): follow redirects (by default it does).
- `stream` (boolean, optional): give an [`HttpResponse`](#HttpResponse) instead of the body.

## HttpResponse {#HttpResponse}

A response whose body is read in parts, with reads like a file's.

## HttpResponse.status {#HttpResponse.status}

The status code.

## HttpResponse.statusText {#HttpResponse.statusText}

The reason phrase.

## HttpResponse.headers {#HttpResponse.headers}

The headers: names lower case, the values of a repeated name joined with `, `.

## HttpResponse.rawheaders {#HttpResponse.rawheaders}

Every header on its own, as a name (lower case) and a value, in the order they came: a header sent several times, such
as `Set-Cookie`, whose values cannot be joined, is several entries. `request` gives the same list as its fifth result.

## HttpResponse.read {#HttpResponse.read}

Read from the body as `file:read` does: a count of bytes, `"l"` (a line without its end, the default), `"L"` (a line
with it) or `"a"` (the rest). `nil` at the end, where `"a"` gives an empty string.

## HttpResponse.lines {#HttpResponse.lines}

An iterator over the lines of the rest of the body, without their ends, as `file:lines` gives them.

## HttpResponse.close {#HttpResponse.close}

Close the response. Reading from it afterwards raises an error.
