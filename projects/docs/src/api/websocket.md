---
module: websocket
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# websocket

WebSocket connections, in Lua only: JavaScript has the global `WebSocket`. The module follows lua-websockets and
lua-http's websocket: there are no events, a connection is read with [`receive`](#WebSocketConnection.receive). `connect` and
`receive` block the program; `websocket/async` has the same functions and waits in the calling task instead, so one
task can receive while another sends. A connection keeps the messages it receives until they are read, so none is
lost while the program does something else (the last 256 are kept), and it keeps the program alive until it is
closed.

## connect {#connect}

Connect to a WebSocket server (`ws:` or `wss:`) and wait until the connection is open. A failure gives `nil` and an
error (`ERR_WEBSOCKET_CONNECT`; with HTTP turned off on the server `ERR_HTTP_DISABLED`).

## WebSocketOptions {#WebSocketOptions}

How to connect.

- `headers` (table, optional): headers of the handshake request.
- `timeout` (number, optional): seconds to wait for the connection.

## WebSocketConnection {#WebSocketConnection}

An open connection.

## WebSocketConnection.url {#WebSocketConnection.url}

The URL connected to.

## WebSocketConnection.headers {#WebSocketConnection.headers}

The handshake response's headers, names lower case, the values of a repeated name joined with `, `.

## WebSocketConnection.rawheaders {#WebSocketConnection.rawheaders}

Every header of the handshake response on its own, as a name (lower case) and a value, in the order they came.

## WebSocketConnection.send {#WebSocketConnection.send}

Send a message: as text (the default; the bytes must be UTF-8) or with the opcode `"binary"` as bytes. `true`, or
`nil` and an error (`ERR_WEBSOCKET_CLOSED`) once the connection is closed.

## WebSocketConnection.receive {#WebSocketConnection.receive}

The next message and its opcode (`"text"` or `"binary"`), waiting at most the given seconds. `nil` and an error once
the connection is closed (`ERR_WEBSOCKET_CLOSED`, with the `closeCode` and `reason`) or when the time is up
(`ETIMEDOUT`).

## WebSocketConnection.close {#WebSocketConnection.close}

Close the connection with the closing handshake and wait for the server's answer; messages still arriving are
dropped. The results are whether it closed cleanly, the close code and the reason. A code is 1000, 1001 or 3000 to
4999, a reason at most 123 bytes.
