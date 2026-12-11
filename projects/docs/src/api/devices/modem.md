---
module: devices/modem
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# modem

A modem sends messages on channels, like frequencies on a radio: any modem can send on a channel, but only
those that opened it receive, and a computer is told of a message by the bus's `modem_message`. Channels are numbers from
0 to 65535. Wireless modems reach 64 blocks (more above y = 96, up to 384 at the top of the world), ender modems any
distance and other dimensions, and wired modems every modem on their cable network, through which they also attach
further devices. The [`dgram`](../dgram.md), [`rednet`](../rednet.md) and [`gps`](../gps.md) modules are built on
modems and are easier to use.

## open {#open}

Opens a channel to receive its messages. A modem has at most 128 channels open; fails beyond that.

## isOpen {#isOpen}

Whether a channel is open.

## close {#close}

Closes a channel: its messages are no longer received.

## closeAll {#closeAll}

Closes every channel.

## transmit {#transmit}

Sends a message on a channel, with a reply channel for answers (which the sender must have open to get them). The channel need not be open to send. A message is a plain value: a boolean, a number, text, bytes (received as bytes), a list or an object; other values (functions) are not sent.

## isWireless {#isWireless}

Whether the modem is wireless (wireless or ender) rather than wired.
