-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- http with HTTP turned off on the server (WebGlobalsHttpTest): a failure to expect, not a missing module.

local prelude = require("/prelude")
local eq = prelude.eq

local body, err = require("http").request("http://127.0.0.1:1/")
eq(body, nil)
eq(err.code, "ERR_HTTP_DISABLED")
body, err = require("http/async").request("http://127.0.0.1:1/")
eq(body, nil)
eq(err.code, "ERR_HTTP_DISABLED")
eq(require("http").parseContentType("text/plain"), "text", "parsing needs no network")
local ws
ws, err = require("websocket").connect("ws://127.0.0.1:1/")
eq(ws, nil)
eq(err.code, "ERR_HTTP_DISABLED")
