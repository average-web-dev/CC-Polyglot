-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `websocket`: WebSocket connections (20.L L6e, after lua-websockets and lua-http's websocket), Lua's form of
--- WebSocket: no events, a connection is read with `receive`. `connect` and `receive` block the program;
--- `websocket/async` waits in the calling task instead.
---
--- ```lua
--- local ws = assert(websocket.connect("wss://example.com/chat"))
--- ws:send("hello")
--- print(ws:receive(10))
--- ws:close()
--- ```

local client = require("internal/websocket_client")

return { connect = client.connect }
