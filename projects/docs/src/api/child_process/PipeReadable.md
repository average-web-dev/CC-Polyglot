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

### In Lua

In Lua the stream is a Lua file, as Lua's own files are: `read` and `lines` read it in Lua's
formats, and a read waits in the calling task while the program's other tasks go on (outside a task it blocks the
program). Its input decoded as keys comes as events instead once a listener for them is added: while one is
there the stream is in event mode, and a read is a mistake that raises an error. There are no `data` and `end`
events and no pausing: what nobody reads stays in the pipe.

## read {#PipeReadable.read}

Reads in Lua's formats: a line (the default), a line with its newline, a number, everything up to the end, or a number
of bytes. Gives nothing for the first format that finds nothing at the end of the input, as Lua's `file:read`.

## lines {#PipeReadable.lines}

Goes through the input line by line (or in the formats given) until its end, as Lua's `file:lines`.

## seek {#PipeReadable.seek}

A stream has no position: gives nothing and the error `ESPIPE`, as Lua's standard files do on a pipe.

## close {#PipeReadable.close}

Stops reading: nothing more is read and the program's listeners go. A pipe ends for its writer too.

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
