---
module: globals
class: WebSocket
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# WebSocket

<!-- seed -->
A WebSocket connection (`ws:`, `wss:`; `http:` and `https:` URLs are mapped). Binary messages arrive as `ArrayBuffer`s
(`binaryType` is always `"arraybuffer"`). `close()` ends the connection without a closing handshake. A connecting or
open socket keeps the program alive until it is closed.

## WebSocket {#WebSocket}

<!-- seed -->
A WebSocket connection (`ws:`, `wss:`; `http:` and `https:` URLs are mapped). Binary messages arrive as `ArrayBuffer`s
(`binaryType` is always `"arraybuffer"`). `close()` ends the connection without a closing handshake. A connecting or
open socket keeps the program alive until it is closed.

## url {#WebSocket.url}

<!-- seed -->


## readyState {#WebSocket.readyState}

<!-- seed -->


## bufferedAmount {#WebSocket.bufferedAmount}

<!-- seed -->


## extensions {#WebSocket.extensions}

<!-- seed -->


## protocol {#WebSocket.protocol}

<!-- seed -->
The subprotocol the server selected.

## binaryType {#WebSocket.binaryType}

<!-- seed -->


## onclose {#WebSocket.onclose}

<!-- seed -->


## onerror {#WebSocket.onerror}

<!-- seed -->


## onmessage {#WebSocket.onmessage}

<!-- seed -->


## onopen {#WebSocket.onopen}

<!-- seed -->


## send {#WebSocket.send}

<!-- seed -->
Send a text (string) or binary message; throws an `InvalidStateError` while connecting.

## close {#WebSocket.close}

<!-- seed -->
`code` must be 1000 or 3000–4999, `reason` at most 123 bytes of UTF-8.

## CONNECTING {#WebSocket.CONNECTING}

<!-- seed -->


## OPEN {#WebSocket.OPEN}

<!-- seed -->


## CLOSING {#WebSocket.CLOSING}

<!-- seed -->


## CLOSED {#WebSocket.CLOSED}

<!-- seed -->


## addEventListener {#WebSocket.addEventListener}

<!-- seed -->

