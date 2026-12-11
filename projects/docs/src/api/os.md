---
module: os
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# os

<!-- seed -->
Node's `os` module: `hostname()`, `uptime()`, `platform()`, `type()`, `release()`, `version()`, `arch()`, `EOL`,
`homedir()`, `tmpdir()`, and `constants.signals`.

## EOL {#EOL}

<!-- seed -->
The end-of-line marker (`'\n'`).

## constants {#constants}

<!-- seed -->
The signals by name (`os.constants.signals.SIGTERM` is 15).

## hostname {#hostname}

<!-- seed -->
The computer's name: its label, or `computer-<id>` if it has none.

## uptime {#uptime}

<!-- seed -->
Seconds since the computer started.

## platform {#platform}

<!-- seed -->
The platform, as `process.platform` reports it.

## type {#type}

<!-- seed -->
The operating system's name: `'CC: Polyglot'`.

## release {#release}

<!-- seed -->
The mod version (`''` if the host does not say).

## version {#version}

<!-- seed -->
The full host string: mod and Minecraft version (`system.getHost()`).

## arch {#arch}

<!-- seed -->
The CPU architecture: `'graaljs'`, the engine computers run JavaScript on.

## homedir {#homedir}

<!-- seed -->
`HOME` if set, otherwise `/`.

## tmpdir {#tmpdir}

<!-- seed -->
`TMPDIR` if set, otherwise `/tmp`.
