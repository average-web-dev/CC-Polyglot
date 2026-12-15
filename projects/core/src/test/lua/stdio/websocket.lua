-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- websocket and websocket/async (20.L L6e): Lua's form of WebSocket against the Kotlin test server
-- (WebGlobalsHttpTest), which answers a text in upper case, "binary" with the bytes 1, 2, 3, "close" by closing with
-- 4001 "bye", and a binary message unchanged.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local websocket = require("websocket")
local websocketAsync = require("websocket/async")
local async = require("async")
local url = "ws://127.0.0.1:" .. require("/server").port .. "/ws"

-- blocking
local ws = assert(websocket.connect(url))
eq(ws.url, url)
eq(type(ws.headers), "table")
local upgrade
for _, header in ipairs(ws.rawheaders) do
    if header[1] == "upgrade" then upgrade = header[2] end
end
eq(string.lower(upgrade), "websocket", "every handshake header on its own, names lower case")
eq(ws:send("hello"), true)
local message, opcode = ws:receive(5)
eq(message, "HELLO")
eq(opcode, "text")
ws:send("binary")
eq(select(2, ws:receive(5)), "binary")
ws:send("\0\255\1", "binary")
message, opcode = ws:receive(5)
eq(message, "\0\255\1", "bytes as they are")
eq(opcode, "binary")

-- messages are kept while the program does something else
ws:send("one")
ws:send("two")
async.sleep(300)
eq(ws:receive(5), "ONE")
eq(ws:receive(5), "TWO")

local none, err = ws:receive(0.2)
eq(none, nil)
eq(err.code, "ETIMEDOUT")
throws(function() ws:send("x", "nope") end, "ERR_INVALID_ARG_VALUE")

-- the server closes
ws:send("close")
none, err = ws:receive(5)
eq(none, nil)
eq(err.code, "ERR_WEBSOCKET_CLOSED")
eq(err.closeCode, 4001)
eq(err.reason, "bye")
none, err = ws:send("late")
eq(none, nil)
eq(err.code, "ERR_WEBSOCKET_CLOSED")
local clean, code, reason = ws:close()
eq(clean, true)
eq(code, 4001)
eq(reason, "bye")

-- we close
ws = assert(websocket.connect(url, { headers = { ["X-Test"] = "1" }, timeout = 5 }))
ws:send("a")
clean, code = ws:close(1000, "done")
eq(clean, true, "closed cleanly")
eq(code, 1000)

-- failures
none, err = websocket.connect("ws://127.0.0.1:1/")
eq(none, nil)
eq(err.code, "ERR_WEBSOCKET_CONNECT")
none, err = websocket.connect("ftp://x/")
eq(none, nil)
ok(err ~= nil, "an invalid URL")
throws(websocket.connect, "ERR_INVALID_ARG_TYPE", 5)

-- async: one task receives while another sends
local wsa = assert(websocketAsync.connect(url))
local reader = async.run(function()
    local got = {}
    for _ = 1, 3 do got[#got + 1] = (wsa:receive(5)) end
    return table.concat(got, ",")
end)
async.run(function()
    for _, word in ipairs({ "x", "y", "z" }) do
        wsa:send(word)
        async.sleep(20)
    end
end)
eq(async.await(reader), "X,Y,Z")
none, err = wsa:receive(0.2)
eq(err.code, "ETIMEDOUT")

-- closing a task that waits stops its wait
local waiting = async.run(function() return wsa:receive() end)
eq(select(2, pcall(async.timeout, 200, waiting)).code, "ERR_TIMEOUT")
wsa:send("after")
eq(wsa:receive(5), "AFTER", "the message was not taken by the closed wait")
eq(wsa:close(), true)

none, err = websocketAsync.connect("ws://127.0.0.1:1/")
eq(none, nil)
eq(err.code, "ERR_WEBSOCKET_CONNECT")
