---
module: url
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# url

URLs as tables and back, in Lua only: JavaScript has the global `URL` and `URLSearchParams`. The functions are
named as in LuaSocket's `socket.url`. Both languages use the same parser, the WHATWG URL Standard's, so a URL reads
the same in each: hosts are lower-cased and international names written in ASCII (Punycode), `.` and `..` segments
resolved, default ports dropped and characters a part may not hold percent-encoded.

## parse {#parse}

A URL's parts ([`UrlParts`](#UrlParts)), resolved against a base URL if one is given. A text that is no URL is a
failure to expect: `nil` and an error (`ERR_INVALID_URL`, with the `input` and `base`).

## build {#build}

A URL from its parts: `scheme` and the others [`parse`](#parse) gives (`href` and `origin` are ignored), each part
percent-encoded where it has to be. Parts that make no URL, such as an `http` URL without a host, give `nil` and an
error (`ERR_INVALID_URL`).

## absolute {#absolute}

A relative URL resolved against a base URL, as text; `nil` and an error (`ERR_INVALID_URL`) if either is no URL.

## escape {#escape}

Every byte but letters, digits and `-_.!~*'()` as `%XX`, as JavaScript's `encodeURIComponent` does: for one value
inside a path or query.

## unescape {#unescape}

`%XX` sequences decoded into their bytes; everything else stays as it is.

## parseQuery {#parseQuery}

Query text (`a=1&b=2`; a leading `?` is skipped, `+` is a space) as a table of names and values. A name given more
than once has the list of its values, in order.

## buildQuery {#buildQuery}

Query text from a table of names and values, the names sorted. A list as the value repeats the name; numbers and
booleans are written as text.

## UrlParts {#UrlParts}

A URL's parts, as [`parse`](#parse) gives them. Parts the URL lacks are `nil`.

- `href` (text): the whole URL, normalized.
- `scheme` (text): the scheme, lower-case, without `:`.
- `user` (text, optional): the user name, percent-encoded.
- `password` (text, optional): the password, percent-encoded.
- `host` (text, optional): a name in ASCII, an IPv4 address or an IPv6 address in brackets.
- `port` (integer, optional): the port; none for the scheme's default.
- `path` (text): the path (`/` for an `http` URL without one).
- `query` (text, optional): the query without `?` (empty for a bare `?`).
- `fragment` (text, optional): the fragment without `#`.
- `origin` (text): `scheme://host[:port]` for `http(s)`, `ws(s)` and `ftp`, else `"null"`.
