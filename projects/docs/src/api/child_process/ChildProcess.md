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

The child's process id.

## tty {#ChildProcess.tty}

The child's controlling terminal; nothing when it has none (its streams are all pipes, or it runs detached).

## stdin {#ChildProcess.stdin}

For a child whose standard input is a pipe: the stream that writes to it. Nothing otherwise.

## stdout {#ChildProcess.stdout}

For a child whose standard output is a pipe: the stream that reads what it writes. Nothing otherwise.

## stderr {#ChildProcess.stderr}

For a child whose standard error is a pipe: the stream that reads what it writes there. Nothing otherwise.

## exitCode {#ChildProcess.exitCode}

The child's exit code once it exited; nothing while it runs or when a signal ended it.

## signalCode {#ChildProcess.signalCode}

The signal that ended the child, such as `SIGTERM`; nothing while it runs or when it exited.

## killed {#ChildProcess.killed}

Whether a signal was sent to the child with `kill`.

## kill {#ChildProcess.kill}

Sends the child a signal, `SIGTERM` if none is given, as `process.kill` with the child's process id does. False if the
child already ended.

## on {#ChildProcess.on}

Adds a listener for an event: `exit` and then `close` when the child ends, with its exit code and the signal that ended
it (one of them is nothing). Returns the object, so calls can be chained.

## once {#ChildProcess.once}

Adds a listener that is removed after its first call.

## off {#ChildProcess.off}

Removes a listener that was added for an event.

## emit {#ChildProcess.emit}

Calls the listeners of an event with the given values, in the order they were added. True if there were any.
