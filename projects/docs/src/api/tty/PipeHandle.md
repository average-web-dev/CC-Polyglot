---
module: tty
class: PipeHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# PipeHandle

<!-- seed -->

## PipeHandle {#PipeHandle}

<!-- seed -->


## getId {#PipeHandle.getId}

<!-- seed -->
The id of this pipe, as carried by the pipe_data and pipe_readable events.

## read {#PipeHandle.read}

<!-- seed -->
Wait until data is available and return it: everything buffered up to the next end of input.

## tryRead {#PipeHandle.tryRead}

<!-- seed -->
Return what can be read now, without waiting.

## write {#PipeHandle.write}

<!-- seed -->
Write text.
Write bytes, taken as Latin-1, one character each (the terminal's character set); as write otherwise.

## isFull {#PipeHandle.isFull}

<!-- seed -->
Whether the pipe holds its capacity or more (a writer should wait for it to drain).

## getCapacity {#PipeHandle.getCapacity}

<!-- seed -->
How many characters the pipe buffers before it is full.

## waitDrain {#PipeHandle.waitDrain}

<!-- seed -->
Wait until the pipe is no longer full (or has ended).

## notifyDrain {#PipeHandle.notifyDrain}

<!-- seed -->
Queue a pipe_drain event for this pipe once it is no longer full, without waiting.

## notifyReadable {#PipeHandle.notifyReadable}

<!-- seed -->
Queue a pipe_readable event for this pipe once something can be read, without waiting.

## acknowledge {#PipeHandle.acknowledge}

<!-- seed -->
Tell the pipe that the pipe_data event it pushed last has been handled, so it pushes the next one.

## setFlowing {#PipeHandle.setFlowing}

<!-- seed -->
Start or stop pushing what becomes readable as pipe_data events (data, or null at end of input) to this computer, instead of keeping it for read.

## isFlowing {#PipeHandle.isFlowing}

<!-- seed -->
Whether data is pushed as pipe_data events.

## end {#PipeHandle.end}

<!-- seed -->
Close the pipe: readers get end of input once the buffered data is read.

## isEnded {#PipeHandle.isEnded}

<!-- seed -->
Whether the pipe was closed with end.

## getBuffered {#PipeHandle.getBuffered}

<!-- seed -->
The number of characters waiting to be read.
