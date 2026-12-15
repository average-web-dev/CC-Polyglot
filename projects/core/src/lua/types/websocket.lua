-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta websocket

---WebSocket connections (after lua-websockets and lua-http's websocket): no events, a connection is read with
---`receive`. `connect` and `receive` block the program; `websocket/async` waits in the calling task.
---@class WebsocketModule
local websocket = {}

---How to connect.
---@class WebSocketOptions
---@field headers? table<string, string> Headers of the handshake request.
---@field timeout? number Seconds to wait for the connection.

---An open connection. It keeps the messages it receives until they are read, and the program alive until closed.
---@class WebSocketConnection
---@field url string The URL connected to.
---@field headers table<string, string> The handshake response's headers, names lower case (a repeated name's values
---joined with `, `).
---@field rawheaders { [1]: string, [2]: string }[] Every header on its own, `{ name, value }` (name lower case) in the
---order received: a header sent several times (`Set-Cookie`) is several entries.
local WebSocketConnection = {}

---Send a message: `opcode` `"text"` (the default; the bytes must be UTF-8) or `"binary"`. True, or nil and an error
---(`ERR_WEBSOCKET_CLOSED`) once the connection is closed.
---@param message string
---@param opcode? "text"|"binary"
---@return true|nil
---@return table|nil err
function WebSocketConnection:send(message, opcode) end

---The next message and its opcode, waiting at most `timeout` seconds (without one, until a message comes). Nil and
---an error once the connection is closed (`ERR_WEBSOCKET_CLOSED`, with `closeCode` and `reason`) or on a timeout
---(`ETIMEDOUT`).
---@param timeout? number
---@return string|nil message
---@return "text"|"binary"|table opcode
function WebSocketConnection:receive(timeout) end

---Close the connection with the closing handshake and wait for the server's answer (messages still arriving are
---dropped): whether it closed cleanly, the close code and the reason.
---@param code? integer 1000, 1001 or 3000 to 4999.
---@param reason? string At most 123 bytes.
---@return boolean clean
---@return integer|nil code
---@return string|nil reason
function WebSocketConnection:close(code, reason) end

---Connect to a WebSocket server (`ws:` or `wss:`), waiting until the connection is open. A failure gives nil and an
---error (`ERR_WEBSOCKET_CONNECT`; `ERR_HTTP_DISABLED` with HTTP turned off).
---@param url string
---@param options? WebSocketOptions
---@return WebSocketConnection|nil
---@return table|nil err
function websocket.connect(url, options) end

return websocket
