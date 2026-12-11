---
title: Finding errors
description: "A computer's log: what its consoles showed, the programs it ran, errors with their stack, as a text file."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Finding errors
A program that fails shows where it failed: `/startup.js:12: something went wrong`. To read more than fits on the
screen, or to copy an error somewhere else, let the computer write a log.

## A computer's log
`/ccpolyglot log on #<id>` makes the computer with that id write its log (see
[the command](../reference/command#log)); `/ccpolyglot log off #<id>` stops it. The log is a text file on the
server, next to the world's computers: `<world>/cc_polyglot/logs/computer-<id>.log`. In single player that is
`saves/<world>/cc_polyglot/logs`. `/ccpolyglot log status` shows which computers write one and where; click a path to
copy it.

The log has a line per line of output, each with the time and where it came from:

```text
2026-12-11 09:48:02.061 [tty0] / $ /fail.js
2026-12-11 09:48:02.078 [kernel] pid 2 started (parent 1): bash /fail.js
2026-12-11 09:48:02.112 [tty0] hello from fail
2026-12-11 09:48:02.123 [tty0] /fail.js:3: kaputt
2026-12-11 09:48:02.125 [kernel] pid 2 failed: Error: kaputt
2026-12-11 09:48:02.125 [kernel]     at boom (/fail.js:3:11)
2026-12-11 09:48:02.125 [kernel]     at Object.<anonymous> (/fail.js:5:1)
2026-12-11 09:48:02.127 [kernel] pid 2 exited with code 1: bash /fail.js
```

- `tty0`, `tty1`, …: what console 0, 1, … showed, as it looked on the screen: the shell's prompt with the command you
  typed, the programs' output and errors. Colours and other escape sequences are left out. Full-screen programs such
  as `vi` are not logged, and neither is input the screen does not show (a password).
- `kernel`: each program that starts (with its command line) and ends (with its exit code, and the signal if one
  ended it, such as `SIGINT` for Ctrl+C), and an error that ended a program, with its whole stack.
- `computer`: the computer turning on and shutting down, and errors that stopped it ("Error running computer").

The log is cut at about 1 MiB: the older part moves to `computer-<id>.log.1`, which replaces the one before.

## Logging every computer
The switch of `/ccpolyglot log` lasts until the server restarts. To log every computer all the time, for example on a
server to debug programs on, set `log_computers = true` in the server config (`cc_polyglot-server.toml`).
`/ccpolyglot log off` still switches a single computer off.
