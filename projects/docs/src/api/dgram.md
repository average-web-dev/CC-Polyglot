---
module: dgram
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dgram

Datagram sockets over modems, as Node.js's `dgram` has them over UDP. A computer's address is its id (a hostname
works too, see [`dns`](./dns.md)); a port is a number from 0 to 65535 and has nothing to do with modem channels.
Datagrams travel on one modem channel (65533) through every modem the computer uses, also through repeaters, and are
delivered once. A message is any plain value (text, a number, a list, an object, bytes) and arrives as it was sent.
There are no IPv6, multicast or connected sockets.

What a message comes with: the sender's id (as text), the family (`computer`), the sender's port, the message's size,
the distance in blocks between the two modems (nothing for another dimension, a wired modem or the same computer) and
whether it was broadcast.

The sender's address can be forged by anyone on the network: it proves nothing. The network is no place for secrets
or for anything that must be authentic.

JS and Lua programs use the same datagrams, also between computers: a Lua table that is a list arrives as an array, an
array as a list. In Lua the socket's methods are called with a colon (`socket:send(…)`), the class is `dgram.Socket`
(`dgram.Socket.new`), and the callbacks run as tasks of their own.

## createSocket {#createSocket}

Makes a socket, optionally with a function for its messages. The type (`udp4` by convention) is ignored; with
`reuseAddr`, several sockets of the computer may bind the same port and each gets the datagrams; a signal closes the
socket when it aborts.

## BROADCAST {#BROADCAST}

The address that reaches every computer. A socket needs broadcasting allowed to send to it.

## Socket {#Socket}

A datagram socket: it binds a port to receive and sends to ports of other computers.

## Socket.on {#Socket.on}

Calls a function for every event of a type: `message` (the message and where it came from), `listening` (bound),
`close` and `error`.

## Socket.once {#Socket.once}

Like `on`, but only for the next event.

## Socket.bind {#Socket.bind}

Receives the datagrams of a port (0 or none: a free port from 49152 up); `listening` follows.

## Socket.send {#Socket.send}

Sends a message (or a part of text or bytes) to a port of a computer, by default this one. An unbound socket binds a
free port first. A function, if given, is called once the datagram is out, with an error or the number of bytes. A
message must be a value a structured copy can make: otherwise nothing is sent and the error is a `DataCloneError`.

## Socket.address {#Socket.address}

Where the socket is bound: this computer's id, the family and the port.

## Socket.close {#Socket.close}

Closes the socket; `close` follows.

## Socket.setBroadcast {#Socket.setBroadcast}

Allows or forbids sending to `BROADCAST`.

## Socket.setTTL {#Socket.setTTL}

How many repeaters may pass the socket's datagrams on: 8 by default, 0 for only the modems in range.

## Socket.ref {#Socket.ref}

Lets a bound socket keep the program alive again (the default).

## Socket.unref {#Socket.unref}

Lets the program end although the socket is bound.

## Socket.hasRef {#Socket.hasRef}

Whether the socket keeps the program alive.

## SocketOptions {#SocketOptions}

How a new socket works.

- `type` (string, optional): accepted and ignored; `udp4` by convention.
- `reuseAddr` (boolean, optional): let several sockets of this computer bind the same port; each gets the datagrams.
- `signal` (abort signal, optional): closes the socket when it aborts.

## RemoteInfo {#RemoteInfo}

Where a received datagram came from.

- `address` (string): the sender's computer id, as a string.
- `family` (string): always `computer`.
- `port` (number): the port it was sent from.
- `size` (number): the size of the message: the length of a string or of binary data, else of its JSON.
- `distance` (number, or nothing): the distance in blocks between the sending and the receiving modem; nothing from
  another dimension, through a wired modem or from this computer.
- `broadcast` (boolean): whether it was sent to every computer.
