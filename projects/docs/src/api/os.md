---
module: os
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# os

The operating system's details, as Node.js's `os` gives them: the computer's name, uptime, platform and version, the
home and temporary directories, the end of line and the signals.

## EOL {#EOL}

The end of a line: a line feed.

## constants {#constants}

The signals by name and number (SIGTERM is 15).

## hostname {#hostname}

The computer's name: its label, or `computer-<id>` without one.

## uptime {#uptime}

The seconds since the computer started.

## platform {#platform}

The platform, as the process reports it: `computercraft`.

## type {#type}

The operating system's name: `CC: Polyglot`.

## release {#release}

The mod's version, or empty when the host does not say.

## version {#version}

The host in full: the mod's and Minecraft's version.

## arch {#arch}

The architecture: `graaljs`, the engine computers run JavaScript on.

## homedir {#homedir}

The home directory: the environment variable `HOME`, else `/`.

## tmpdir {#tmpdir}

The directory for temporary files: the environment variable `TMPDIR`, else `/tmp`.
