---
module: dgram
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dgram

<!-- seed -->

## createSocket {#createSocket}

<!-- seed -->


## BROADCAST {#BROADCAST}

<!-- seed -->
The address that reaches every computer (the sending socket needs `setBroadcast(true)`).

## Socket {#Socket}

<!-- seed -->


## Socket.on {#Socket.on}

<!-- seed -->
'message' (message, rinfo), 'listening', 'close', 'error'.

## Socket.once {#Socket.once}

<!-- seed -->


## Socket.bind {#Socket.bind}

<!-- seed -->
Receive datagrams for `port` (0 or none: a free port ≥ 49152); 'listening' follows.

## Socket.send {#Socket.send}

<!-- seed -->
Send a message — any plain value: string, number, array, object, `Uint8Array` — to `port` of a computer
(default: this one). An unbound socket binds a free port first. `callback(error, bytes)` runs once it is out.
The message must be structured-cloneable (as for `structuredClone`; no functions): otherwise nothing is sent
and the error is a `DataCloneError`.

## Socket.address {#Socket.address}

<!-- seed -->


## Socket.close {#Socket.close}

<!-- seed -->


## Socket.setBroadcast {#Socket.setBroadcast}

<!-- seed -->
Allow sending to `BROADCAST`.

## Socket.setTTL {#Socket.setTTL}

<!-- seed -->
How many repeaters may pass the socket's datagrams on (default 8; 0: only modems in range).

## Socket.ref {#Socket.ref}

<!-- seed -->
A bound socket keeps the program alive (default); `unref()` lets the program end.

## Socket.unref {#Socket.unref}

<!-- seed -->


## Socket.hasRef {#Socket.hasRef}

<!-- seed -->

