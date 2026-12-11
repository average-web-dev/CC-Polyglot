---
module: globals
class: WebSocket
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# WebSocket

A WebSocket connection, as in a browser, under the server's rules for HTTP. `ws:` and `wss:` URLs are used as they
are, `http:` and `https:` ones as their WebSocket counterparts. Binary messages arrive as byte buffers. Closing ends
the connection without a closing handshake. A connecting or open socket keeps the program alive until it closes.

## WebSocket {#WebSocket}

Opens a connection to a URL, optionally asking for one of several subprotocols. Fails with `SyntaxError` for a URL
that is no WebSocket URL.

## url {#WebSocket.url}

The URL connected to.

## readyState {#WebSocket.readyState}

The state of the connection: connecting (0), open (1), closing (2) or closed (3).

## bufferedAmount {#WebSocket.bufferedAmount}

The bytes waiting to be sent: always 0, as a message is handed over at once.

## extensions {#WebSocket.extensions}

The extensions the server chose: always empty.

## protocol {#WebSocket.protocol}

The subprotocol the server chose, or empty.

## binaryType {#WebSocket.binaryType}

How binary messages arrive: always as byte buffers (`arraybuffer`); `blob` is not supported.

## onclose {#WebSocket.onclose}

The function called for `close`, with a [close event](../globals.md#CloseEvent).

## onerror {#WebSocket.onerror}

The function called for `error`: the connection failed.

## onmessage {#WebSocket.onmessage}

The function called for `message`, with a [message event](../globals.md#MessageEvent).

## onopen {#WebSocket.onopen}

The function called for `open`: the connection is open.

## send {#WebSocket.send}

Sends a message: text as a text frame, bytes as a binary frame. Fails with `InvalidStateError` while connecting.

## close {#WebSocket.close}

Closes the connection, optionally with a code (1000, or 3000 to 4999) and a reason (at most 123 bytes of UTF-8).

## CONNECTING {#WebSocket.CONNECTING}

The state of a connecting socket: 0.

## OPEN {#WebSocket.OPEN}

The state of an open socket: 1.

## CLOSING {#WebSocket.CLOSING}

The state of a closing socket: 2.

## CLOSED {#WebSocket.CLOSED}

The state of a closed socket: 3.

## addEventListener {#WebSocket.addEventListener}

Calls a function for every event of a type (`open`, `message`, `error`, `close`), as for any event target.
