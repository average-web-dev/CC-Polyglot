-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- url (20.L L6c): Lua's form of URL and URLSearchParams, over the WHATWG parser JS uses too. Expected failures give
-- nil and an error object (L6 Q1), misuse raises. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local url = require("url")

-- parse
local u = url.parse("HTTPS://user:pa%20ss@Example.COM:8443/a/./b/../c?x=1&y=2#frag")
eq(u.href, "https://user:pa%20ss@example.com:8443/a/c?x=1&y=2#frag")
eq(u.scheme, "https")
eq(u.user, "user")
eq(u.password, "pa%20ss", "percent-encoded, as in the URL")
eq(u.host, "example.com")
eq(u.port, 8443)
eq(u.path, "/a/c")
eq(u.query, "x=1&y=2")
eq(u.fragment, "frag")
eq(u.origin, "https://example.com:8443")

u = url.parse("http://example.com:80")
eq(u.port, nil, "the default port is none")
eq(u.path, "/")
eq(u.query, nil)
eq(u.fragment, nil)
eq(u.user, nil)
eq(url.parse("http://x/?").query, "", "a bare ? is an empty query")
eq(url.parse("http://[0:0::1]/").host, "[::1]")
eq(url.parse("http://0x7f.1/").host, "127.0.0.1")
eq(url.parse("http://bücher.de/").host, "xn--bcher-kva.de")
eq(url.parse("http://x/a b").path, "/a%20b")
eq(url.parse("mailto:someone@example.com").path, "someone@example.com")
eq(url.parse("mailto:someone@example.com").origin, "null")

eq(url.parse("../d?q", "http://h/a/b/c").href, "http://h/a/d?q")
local bad, err = url.parse("no scheme")
eq(bad, nil)
eq(err.code, "ERR_INVALID_URL")
eq(err.input, "no scheme")
bad, err = url.parse("http://[::1")
eq(bad, nil)
eq(err.code, "ERR_INVALID_URL")
eq(select(2, pcall(assert, url.parse("x"))).code, "ERR_INVALID_URL", "assert raises the error object")
throws(url.parse, "ERR_INVALID_ARG_TYPE", 5)

-- absolute
eq(url.absolute("http://h/a/b", "c"), "http://h/a/c")
eq(url.absolute("http://h/a/b", "//other/x"), "http://other/x")
eq(url.absolute("http://h/a/b", "https://z/"), "https://z/")
bad, err = url.absolute("not a base", "c")
eq(bad, nil)
eq(err.code, "ERR_INVALID_URL")

-- build
eq(url.build({ scheme = "http", host = "example.com" }), "http://example.com/")
eq(url.build({ scheme = "https", host = "h", port = 8080, path = "/a b", query = "q=1", fragment = "f" }),
    "https://h:8080/a%20b?q=1#f")
eq(url.build({ scheme = "https", host = "h", port = 443 }), "https://h/", "the default port is dropped")
eq(url.build({ scheme = "ftp", host = "h", user = "me", password = "p@ss" }), "ftp://me:p%40ss@h/")
eq(url.build({ scheme = "mailto", path = "a@b.c" }), "mailto:a@b.c")
eq(url.build({ scheme = "http", host = "h", query = "" }), "http://h/?")
local parts = url.parse("https://user@h:1/p?q#f")
eq(url.build(parts), "https://user@h:1/p?q#f", "parse and build round-trip")
bad, err = url.build({ scheme = "http" })
eq(bad, nil, "a special scheme needs a host")
eq(err.code, "ERR_INVALID_URL")
throws(url.build, "ERR_INVALID_ARG_TYPE", {})
throws(url.build, "ERR_OUT_OF_RANGE", { scheme = "http", host = "h", port = 70000 })

-- escape / unescape
eq(url.escape("a b&c/ü"), "a%20b%26c%2F%C3%BC")
eq(url.escape("-_.!~*'()"), "-_.!~*'()")
eq(url.escape("\255"), "%FF", "bytes, not text")
eq(url.unescape("a%20b%2f%C3%BC%zz"), "a b/ü%zz")
eq(url.unescape("%FF"), "\255")

-- parseQuery / buildQuery
local q = url.parseQuery("?a=1&b=x+y&a=2&c&d=%C3%BC")
eq(q.a[1], "1")
eq(q.a[2], "2")
eq(q.b, "x y")
eq(q.c, "")
eq(q.d, "ü")
eq(next(url.parseQuery("")), nil)
eq(url.buildQuery({ b = "x y", a = { 1, 2 }, c = true, d = "ü&" }), "a=1&a=2&b=x+y&c=true&d=%C3%BC%26")
eq(url.buildQuery({}), "")
throws(url.buildQuery, "ERR_INVALID_ARG_TYPE", { a = {} , b = function() end })
ok(url.parseQuery(url.buildQuery({ k = "v=1&w" })).k == "v=1&w", "round-trip")
