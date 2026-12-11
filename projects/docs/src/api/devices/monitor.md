---
module: devices/monitor
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# monitor

<!-- seed -->

## setTextScale {#setTextScale}

<!-- seed -->
Set the scale of this monitor.

## getTextScale {#getTextScale}

<!-- seed -->
Get the monitor's current text scale.

## getTty {#getTty}

<!-- seed -->
The TTY of this monitor: text and ANSI escape sequences written to its stdout appear on the monitor, and touches arrive in its stdin as mouse input once a program asks for it (ESC [ ? 1000 h).
