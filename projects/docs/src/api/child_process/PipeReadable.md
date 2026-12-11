---
module: child_process
class: PipeReadable
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# PipeReadable

## PipeReadable {#PipeReadable}

The reading end of a pipe, such as the standard output of a child whose output is piped. It reads text, as Node's
readable streams do, and ends when the writer closed the pipe and everything was read.

## fd {#PipeReadable.fd}

A number for the stream, as Node streams have one.

## isTTY {#PipeReadable.isTTY}

Always false: a pipe is no terminal.

## readable {#PipeReadable.readable}

Always true.

## readableFlowing {#PipeReadable.readableFlowing}

Whether data flows to the listeners: nothing until someone reads, true while flowing, false once paused.

## readableEnded {#PipeReadable.readableEnded}

Whether the writer closed the pipe and everything was read.

## pause {#PipeReadable.pause}

Stops the flow of data to the listeners; the data waits in the pipe.

## resume {#PipeReadable.resume}

Starts the flow of data to the listeners again.

## isPaused {#PipeReadable.isPaused}

Whether the flow was paused.

## setEncoding {#PipeReadable.setEncoding}

Accepted for compatibility: a pipe always gives text.

## ref {#PipeReadable.ref}

Lets the stream keep the program running while it waits for data (the default).

## unref {#PipeReadable.unref}

Lets the program end even if the stream still waits for data.

## readSync {#PipeReadable.readSync}

Waits until data is available and gives it; nothing at the end. Not part of Node.

## destroy {#PipeReadable.destroy}

Closes the reading end at once; data still in the pipe is dropped.

## on {#PipeReadable.on}

Adds a listener for an event: `data` with each chunk of text, `end` once everything was read, then `close`. Returns the
object, so calls can be chained.

## once {#PipeReadable.once}

Adds a listener that is removed after its first call.

## off {#PipeReadable.off}

Removes a listener that was added for an event.

## removeListener {#PipeReadable.removeListener}

The same as `off`.

## removeAllListeners {#PipeReadable.removeAllListeners}

Removes every listener of an event, or of every event if none is named.

## emit {#PipeReadable.emit}

Calls the listeners of an event with the given values, in the order they were added. True if there were any.

## listenerCount {#PipeReadable.listenerCount}

How many listeners an event has.

## setRawMode {#PipeReadable.setRawMode}

Missing on a pipe: only a terminal has a raw mode. Programs check for it before calling it.

## isRaw {#PipeReadable.isRaw}

Missing on a pipe, as `setRawMode` is.
