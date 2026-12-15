-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- http and http/async (20.L L6d): Lua's form of fetch, against the Kotlin test server (WebGlobalsHttpTest). A
-- failure gives nil and an error object (L6 Q1), an error status is a response.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local http = require("http")
local httpAsync = require("http/async")
local async = require("async")
local json = require("json")
local base = "http://127.0.0.1:" .. require("/server").port

-- request
local body, status, headers, statusText = http.request(base .. "/")
eq(body, "Hello, world!")
eq(status, 200)
eq(statusText, "OK")
eq(type(headers), "table")

body, status, headers = assert(http.request(base .. "/json"))
eq(headers["content-type"], "application/json", "names are lower case")
eq(json.decode(body).hello, "world")

-- A header sent twice: joined in headers, apart in rawheaders (Set-Cookie's values cannot be joined).
local rawheaders
body, status, headers, statusText, rawheaders = assert(http.request(base .. "/cookies"))
eq(headers["set-cookie"], "a=1; Expires=Wed, 21 Oct 2026 07:28:00 GMT, b=2")
local cookies = {}
for _, header in ipairs(rawheaders) do
    if header[1] == "set-cookie" then cookies[#cookies + 1] = header[2] end
end
eq(cookies, { "a=1; Expires=Wed, 21 Oct 2026 07:28:00 GMT", "b=2" })
local streamed = assert(http.request({ url = base .. "/cookies", stream = true }))
eq(#streamed.rawheaders, #rawheaders, "the stream form has them too")
streamed:close()

body, status = http.request(base .. "/status/404")
eq(body, "nothing here", "an error status is a response")
eq(status, 404)
eq(select(2, http.request(base .. "/status/500")), 500)
eq(select(2, http.request(base .. "/status/201")), 201)

eq(http.request(base .. "/redirect"), "Hello, world!", "redirects are followed by default")
eq(select(2, http.request({ url = base .. "/redirect", redirect = false })), 302)

eq(http.request(base .. "/binary"), "\0\255\128\10\200\65", "bytes as they are")

local info = json.decode(assert(http.request({
    url = base .. "/info", method = "POST", body = "h\195\169llo", headers = { ["X-Custom"] = "yes", ["X-N"] = 5 },
})))
eq(info.method, "POST")
eq(info.body, "héllo")
eq(info.headers["x-custom"], "yes")
eq(info.headers["x-n"], "5")
eq(json.decode(assert(http.request({ url = base .. "/info", method = "DELETE" }))).method, "DELETE")

-- failures
local none, err = http.request("http://127.0.0.1:1/")
eq(none, nil)
eq(err.code, "ERR_HTTP_REQUEST")
ok(type(err.message) == "string" and #err.message > 0)
eq(select(2, pcall(assert, http.request("http://127.0.0.1:1/"))).code, "ERR_HTTP_REQUEST", "assert raises it whole")
none, err = http.request("not a url")
eq(none, nil)
ok(err ~= nil, "an invalid URL is an error")
none, err = http.request({ url = base .. "/hang", timeout = 0.3 })
eq(none, nil, "a timeout is a failure")
eq(err.code, "ERR_HTTP_REQUEST")
throws(http.request, "ERR_INVALID_ARG_TYPE", 5)
throws(http.request, "ERR_INVALID_ARG_TYPE", { url = base, method = 1 })

-- streams
local response = assert(http.request({ url = base .. "/", stream = true }))
eq(response.status, 200)
eq(response.statusText, "OK")
eq(response:read(5), "Hello")
eq(response:read("a"), ", world!")
eq(response:read(1), nil, "nil at the end")
eq(response:read("a"), "")
response:close()
throws(function() response:read("a") end, "ERR_STREAM_CLOSED")

response = assert(http.request({ url = base .. "/json", stream = true }))
local lines = {}
for line in response:lines() do lines[#lines + 1] = line end
eq(#lines, 1)
eq(json.decode(lines[1]).list[3], 3)
response:close()

-- parseContentType
local kind, subtype, params = http.parseContentType('Text/HTML; Charset="utf-8"; q=1;bad;=x')
eq(kind, "text")
eq(subtype, "html")
eq(params.charset, "utf-8")
eq(params.q, "1")
eq(params.bad, nil)
none, err = http.parseContentType("text")
eq(none, nil)
eq(err.code, "ERR_INVALID_MIME_SYNTAX")

-- http/async: tasks run while a request waits, closing a task aborts its request
local a = async.run(function() return httpAsync.request(base .. "/seq") end)
local b = async.run(function() return httpAsync.request(base .. "/seq") end)
local first, second = async.await(a), async.await(b)
ok((first == "1" and second == "2") or (first == "2" and second == "1"), "both answered: " .. first .. ", " .. second)

body, status = httpAsync.request(base .. "/status/404")
eq(status, 404)
none, err = httpAsync.request("http://127.0.0.1:1/")
eq(none, nil)
eq(err.code, "ERR_HTTP_REQUEST")

local hanging = async.run(function() return httpAsync.request(base .. "/hang") end)
local timedOut = select(2, pcall(async.timeout, 300, hanging))
eq(timedOut.code, "ERR_TIMEOUT", "the request was given up")
