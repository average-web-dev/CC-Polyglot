---
module: gps
group: Network
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# gps

Positioning with modems. Hosts, computers with a known position that run the `gps-host` service, answer with their
position; from the distances to them, a computer, turtle or pocket computer works out where its modem is. A modem
block measures from the computer it is attached to, a turtle's or pocket computer's modem from the turtle or the
player. Locating waits for the answers, so it is in the promise flavour (`gps/promises`).

In Lua `locate` is in `gps/async` and waits in the calling task; until Lua has `geometry`, the position is a plain
table `{ x, y, z }`.

## GPS_PORT {#GPS_PORT}

The port the hosts listen on: 65534.

## locate {#locate}

Where this computer is, from the distances to the hosts that answer within a timeout (`gps.timeout`, 2 seconds by
default). It needs four hosts in range that do not lie in one plane (three do when the computer is not on the far side
of their plane); wireless modems measure only within a dimension. Nothing when there is no single answer, or the
distances do not fit the hosts' positions.

## LocateOptions {#LocateOptions}

How `locate` asks.

- `timeout` (number, optional): how long to wait for answers, in seconds; the `gps.timeout` setting (2) if not given.
