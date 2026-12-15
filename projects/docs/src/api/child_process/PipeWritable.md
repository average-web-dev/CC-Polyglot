---
module: child_process
class: PipeWritable
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# PipeWritable

## PipeWritable {#PipeWritable}

The writing end of a pipe, such as the standard input of a child whose input is piped, as Node's writable streams.
A pipe holds as much as the server's pipe capacity: when it is full, a write says so and a `drain` event follows once
the reader caught up. Code that waits writes into a full pipe by waiting, a write larger than the pipe in pieces. Code
that does not wait (async code) keeps the data in the pipe, up to four times the capacity, beyond which the data is
dropped and the stream fails with `ENOBUFS`: such code writes in pieces and waits for `drain` once `write` returns
false.

### In Lua

In Lua the stream is a Lua file, as Lua's own files are: `write` takes strings and numbers and
gives the stream back, or nothing and the error; `setvbuf` and `flush` buffer instead of `cork`. There are no write
callbacks and no `drain`, `finish` or `error` events: a write to a full pipe waits in the calling task until the
reader caught up, and a write whose reader is gone gives the error `EPIPE`.

## flush {#PipeWritable.flush}

Sends what the stream buffered.

## setvbuf {#PipeWritable.setvbuf}

How much the stream buffers before it sends: nothing (each write at once, the default), everything until `flush` or
`close`, or each line once it is complete, as Lua's `file:setvbuf`.

## seek {#PipeWritable.seek}

A stream has no position: gives nothing and the error `ESPIPE`.

## fd {#PipeWritable.fd}

A number for the stream, as Node streams have one.

## isTTY {#PipeWritable.isTTY}

Always false: a pipe is no terminal.

## writable {#PipeWritable.writable}

Whether the stream can still be written to: false once it was ended or destroyed.

## writableEnded {#PipeWritable.writableEnded}

Whether `end` was called.

## end {#PipeWritable.end}

Closes the pipe, after writing a last piece of data if one is given: the reader sees the end of input once it read what
was written. A function given is called when everything is written.

## destroy {#PipeWritable.destroy}

Closes the writing end at once; data the stream still holds is dropped.

## on {#PipeWritable.on}

Adds a listener for an event: `drain` when a full pipe has room again, `finish` once everything was written after `end`,
`close`, and `error` with the error. Returns the object, so calls can be chained.

## once {#PipeWritable.once}

Adds a listener that is removed after its first call.

## off {#PipeWritable.off}

Removes a listener that was added for an event.

## removeListener {#PipeWritable.removeListener}

The same as `off`.

## removeAllListeners {#PipeWritable.removeAllListeners}

Removes every listener of an event, or of every event if none is named.

## emit {#PipeWritable.emit}

Calls the listeners of an event with the given values, in the order they were added. True if there were any.

## listenerCount {#PipeWritable.listenerCount}

How many listeners an event has.

## write {#PipeWritable.write}

Writes text or binary data into the pipe. False when the pipe is now full: the program should wait for `drain` before it
writes more. A function given is called once the data is in the pipe.

## columns {#PipeWritable.columns}

Missing on a pipe: only a terminal has a width.

## rows {#PipeWritable.rows}

Missing on a pipe: only a terminal has a height.

## hasColors {#PipeWritable.hasColors}

Whether the stream shows colours: false for a pipe.
