---
module: child_process
class: PipeWritable
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# PipeWritable

<!-- seed -->

## PipeWritable {#PipeWritable}

<!-- seed -->
The writing end of a pipe (a piped child's stdin): Node's Writable. A pipe has a capacity (the server's
`pipe_capacity`): above it write() returns false and 'drain' follows once the reader caught up; synchronous code
writing to a full pipe waits, async code buffers on up to four times the capacity (then 'error' ENOBUFS).

## fd {#PipeWritable.fd}

<!-- seed -->


## isTTY {#PipeWritable.isTTY}

<!-- seed -->


## writable {#PipeWritable.writable}

<!-- seed -->


## writableEnded {#PipeWritable.writableEnded}

<!-- seed -->


## end {#PipeWritable.end}

<!-- seed -->
Close the pipe: the reader sees the end of input once it read what was written.

## destroy {#PipeWritable.destroy}

<!-- seed -->


## on {#PipeWritable.on}

<!-- seed -->


## once {#PipeWritable.once}

<!-- seed -->


## off {#PipeWritable.off}

<!-- seed -->


## removeListener {#PipeWritable.removeListener}

<!-- seed -->


## removeAllListeners {#PipeWritable.removeAllListeners}

<!-- seed -->


## emit {#PipeWritable.emit}

<!-- seed -->


## listenerCount {#PipeWritable.listenerCount}

<!-- seed -->


## write {#PipeWritable.write}

<!-- seed -->


## columns {#PipeWritable.columns}

<!-- seed -->


## rows {#PipeWritable.rows}

<!-- seed -->


## hasColors {#PipeWritable.hasColors}

<!-- seed -->
Whether the stream shows colours (a colour TTY).
