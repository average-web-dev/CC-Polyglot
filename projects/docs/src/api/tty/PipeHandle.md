---
module: tty
class: PipeHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# PipeHandle

## PipeHandle {#PipeHandle}

A pipe as the system holds it: text written at one end is read at the other, in order. A pipe has a capacity; above it,
it counts as full and writers should wait for it to drain.

## getId {#PipeHandle.getId}

The pipe's id, as its `pipe_data`, `pipe_readable` and `pipe_drain` events carry it.

## read {#PipeHandle.read}

Waits until something can be read and gives everything buffered up to the next end of input; nothing once the pipe ended
and everything was read.

## tryRead {#PipeHandle.tryRead}

Gives what can be read now, without waiting.

## write {#PipeHandle.write}

Writes text, or binary data taken as one character per byte (Latin-1, the terminal's character set).

## isFull {#PipeHandle.isFull}

Whether the pipe holds its capacity or more, so a writer should wait for it to drain.

## getCapacity {#PipeHandle.getCapacity}

How many characters the pipe holds before it is full.

## waitDrain {#PipeHandle.waitDrain}

Waits until the pipe is no longer full, or ended.

## notifyDrain {#PipeHandle.notifyDrain}

Queues a `pipe_drain` event for the pipe once it is no longer full, without waiting.

## notifyReadable {#PipeHandle.notifyReadable}

Queues a `pipe_readable` event for the pipe once something can be read, without waiting.

## acknowledge {#PipeHandle.acknowledge}

Tells the pipe that its last `pipe_data` event was handled, so it sends the next one.

## setFlowing {#PipeHandle.setFlowing}

Starts or stops sending what becomes readable as `pipe_data` events (with the data, or nothing at the end of input),
instead of keeping it for `read`.

## isFlowing {#PipeHandle.isFlowing}

Whether the pipe sends what becomes readable as `pipe_data` events.

## end {#PipeHandle.end}

Closes the pipe: readers get the end of input once they read what is buffered.

## isEnded {#PipeHandle.isEnded}

Whether the pipe was closed with `end`.

## getBuffered {#PipeHandle.getBuffered}

How many characters wait to be read.
