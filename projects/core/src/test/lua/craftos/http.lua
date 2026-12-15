-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's http in CraftOS (20.3 D), run by WebGlobalsHttpTest against the test server: CC's own http.lua over
-- CraftOS's native layer. Responses, failures with their response, repeated headers, binary reads, checkURL, the
-- event form paired by URL, and websockets (receive in CraftOS's event queue, a timeout, the server's close).

local port = dofile("/server.lua").port
local base = "http://127.0.0.1:" .. port
local socket = "ws://127.0.0.1:" .. port .. "/ws"

local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local response = assert(http.get(base .. "/json"))
local code, status = response.getResponseCode()
eq(200, code, "the status code")
eq("OK", status, "the status message")
eq('{"hello":"world","list":[1,2,3]}', response.readAll(), "the body")
eq("application/json", response.getResponseHeaders()["content-type"], "a header")
response.close()

local cookies = assert(http.get(base .. "/cookies"))
eq("a=1; Expires=Wed, 21 Oct 2026 07:28:00 GMT,b=2", cookies.getResponseHeaders()["set-cookie"], "repeated headers")
cookies.close()

local missing, reason, failed = http.get(base .. "/status/404")
eq(nil, missing, "a 404 is a failure")
eq("Not Found", reason, "the failure's reason")
eq(404, (failed.getResponseCode()), "the failure's response")
eq("nothing here", failed.readAll(), "the failure's body")
failed.close()

local posted = assert(http.post(base .. "/info", "some body", { ["X-Test"] = "yes", Ignored = 1 }))
local info = textutils.unserialiseJSON(posted.readAll())
eq("POST", info.method, "post's method")
eq("some body", info.body, "post's body")
eq("yes", info.headers["x-test"], "a header sent")
eq(nil, info.headers["ignored"], "a header that is not a string")
posted.close()

local put = assert(http.request { url = base .. "/info", method = "PUT", body = "x" } and select(3, os.pullEvent("http_success")))
eq("PUT", textutils.unserialiseJSON(put.readAll()).method, "a method from the options")
put.close()

local binary = assert(http.get(base .. "/binary", nil, true))
eq(0, binary.read(), "a byte")
eq("\255\128\n", binary.read(3), "bytes")
binary.close()

eq(true, http.request(base .. "/json"), "request queues")
local _, url, queued = os.pullEvent("http_success")
eq(base .. "/json", url, "the event's URL")
queued.close()

eq(true, http.checkURL(base .. "/"), "a good URL")
local ok, why = http.checkURL("not a url")
eq(false, ok, "a malformed URL")
eq("string", type(why), "the reason")
local none, err = http.get("not a url")
eq(nil, none, "no request for a malformed URL")
eq("string", type(err), "the request's reason")

local ws = assert(http.websocket(socket))
ws.send("hello")
eq("HELLO", ws.receive(5), "a text message")
ws.send("binary")
local message, isBinary = ws.receive(5)
eq("\1\2\3", message, "a binary message")
eq(true, isBinary, "the binary flag")
eq(nil, ws.receive(0.2), "a timeout")
ws.send("close")
eq(nil, ws.receive(5), "the server closed")
eq(false, (pcall(ws.receive)), "a closed websocket")

http.websocketAsync(socket)
local _, opened, second = os.pullEvent("websocket_success")
eq(socket, opened, "websocket_success's URL")
second.send("close")
local _, closedUrl, closeReason, closeCode = os.pullEvent("websocket_closed")
eq(socket, closedUrl, "websocket_closed's URL")
eq("bye", closeReason, "the close reason")
eq(4001, closeCode, "the close code")

print("http ok")
