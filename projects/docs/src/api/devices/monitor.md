---
module: devices/monitor
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# monitor

A monitor shows a terminal in the world, on one side of its blocks. It is a TTY: programs draw on it by writing
text and escape sequences to it (through a `Term`, say), or run on it with it as their TTY (`monitor right prog`); the
device holds only the monitor's settings. Normal monitors show no colours, advanced ones do and can be right-clicked,
which the bus announces as `monitor_touch`. A change of size (more blocks, another text scale) is announced as
`monitor_resize`.

## setTextScale {#setTextScale}

Sets the text scale, a multiple of 0.5 from 0.5 to 5: larger text, fewer cells.

## getTextScale {#getTextScale}

The text scale.

## getTty {#getTty}

The monitor's TTY: what is written to its output appears on the monitor, and touches arrive in its input as mouse input once a program asks for it.
