---
module: child_process
class: ChildProcess
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# ChildProcess

## ChildProcess {#ChildProcess}

A program started with `spawn`: its pid, its terminal, the pipes to its input and from its output and error output
(where they are pipes), its exit code or the signal that ended it once it ended, and a way to send it a signal. It
emits `exit` and then `close`, with the exit code and the signal, when the program ends.

## pid {#ChildProcess.pid}

<!-- seed -->


## tty {#ChildProcess.tty}

<!-- seed -->
The child's controlling TTY, or null (pipes only, detached).

## stdin {#ChildProcess.stdin}

<!-- seed -->
For a piped stdin: write to the child (null otherwise).

## stdout {#ChildProcess.stdout}

<!-- seed -->
For a piped stdout / stderr: what the child writes (null otherwise).

## stderr {#ChildProcess.stderr}

<!-- seed -->


## exitCode {#ChildProcess.exitCode}

<!-- seed -->


## signalCode {#ChildProcess.signalCode}

<!-- seed -->


## killed {#ChildProcess.killed}

<!-- seed -->


## kill {#ChildProcess.kill}

<!-- seed -->
Send the child a signal (default 'SIGTERM'), as process.kill(child.pid, signal). False if it already exited.

## on {#ChildProcess.on}

<!-- seed -->


## once {#ChildProcess.once}

<!-- seed -->


## off {#ChildProcess.off}

<!-- seed -->


## emit {#ChildProcess.emit}

<!-- seed -->

