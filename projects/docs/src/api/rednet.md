---
module: rednet
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rednet

Messages between computers over modems: a message goes to a computer by id or hostname, or to every computer in
range, optionally with a protocol, and computers can host a protocol under a name for others to look up. Messages are
plain values (text, numbers, lists, objects, maps, bytes). On the wire it is CC: Tweaked's rednet, so CraftOS
computers and CC programs understand it in both directions, repeaters included: a message goes out on the recipient's
channel and again on the repeat channel, and lookups are CC's (protocol `dns`, whose requests and responses `receive`
sees too, as in CC). A CraftOS session and a program of the OS on the same computer do not reach each other.

A received message has its sender's id, the message, its protocol and the distance between the modems (nothing for
another dimension or this computer). Messages that arrive before the program's first use of rednet are not kept.
Sending, receiving and looking up wait for the network, so they are in the promise flavour (`rednet/promises`); the
plain module has the listeners and hosting.

Lua has CC's form: `rednet.receive(protocol, timeout)` gives the sender, the message, its protocol and the distance as
several results (nil after the timeout), a listener gets the same values, and `lookup` without a name gives every host
as several results. `send`, `broadcast`, `receive` and `lookup` wait in the calling task (the process's other tasks run
meanwhile), in `rednet` and in `rednet/async` alike. JS and Lua programs exchange the same messages.

## CHANNEL_BROADCAST {#CHANNEL_BROADCAST}

The modem channel of messages to every computer, 65535; also the recipient a broadcast names.

## CHANNEL_REPEAT {#CHANNEL_REPEAT}

The modem channel repeaters listen on, 65533: every message is sent there too. Receivers listen there, so it is open
on every modem of the computer (the datagrams of `dgram` use it as well).

## MAX_ID_CHANNELS {#MAX_ID_CHANNELS}

How many channels are reserved for computer ids, 65500: a message to a computer goes out on its id modulo this.

## on {#on}

Calls a function for every message that nobody is waiting to receive; it takes the place of the queue.

## off {#off}

Stops calling a function that `on` added.

## host {#host}

Answers lookups for a protocol under a name. Keeps the program alive.

## unhost {#unhost}

Stops answering lookups for a protocol (under a name, or under all of them).

## send {#send}

Sends a message to a computer, by id or hostname, optionally with a protocol. Gives whether it went out, not whether
it arrived.

## broadcast {#broadcast}

Sends a message to every computer in range, and to this computer's other programs.

## receive {#receive}

The next message (optionally only of a protocol, or from a computer): from the queue, or as it arrives. Nothing after
a timeout in seconds; without one it waits for ever.

## lookup {#lookup}

Asks who hosts a protocol: under a name, the first computer that answers (or nothing), without a name, every computer
that hosts it.

## Message {#Message}

A received message.

- `sender` (number): the sender's computer id.
- `message` (any): what was sent.
- `protocol` (string, optional): the protocol it was sent with; none if it was sent without one.
- `distance` (number, or nothing): the distance in blocks between the modems; nothing from another dimension or from
  this computer.

## ReceiveOptions {#ReceiveOptions}

Which message `receive` waits for, and how long.

- `protocol` (string, optional): only messages sent with this protocol.
- `from` (number, optional): only messages from this computer.
- `timeout` (number, optional): how long to wait, in seconds; then the result is nothing. Without it, wait until a
  message arrives.
