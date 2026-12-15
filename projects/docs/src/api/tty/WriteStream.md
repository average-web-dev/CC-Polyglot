---
module: tty
class: WriteStream
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# WriteStream

An output stream of a terminal: what a program writes, shown on the device. Text wraps at the right edge and
scrolls; control characters and escape sequences (colours, cursor movement, erasing) are interpreted.

## WriteStream {#WriteStream}

Makes an output stream of a terminal.

### In Lua

In Lua the stream is a Lua file, as `io.stdout` is (it is `process.stdout`): `write` takes strings and numbers and
gives the stream back, or nothing and the error; `setvbuf` and `flush` buffer instead of `cork`. There are no write
callbacks and no `drain`, `finish` or `error` events: a write to a full pipe waits in the calling task until the
reader caught up, and a write whose reader is gone gives the error `EPIPE`.

## flush {#WriteStream.flush}

Sends what the stream buffered.

## setvbuf {#WriteStream.setvbuf}

How much the stream buffers before it sends: nothing (each write at once, the default), everything until `flush` or
`close`, or each line once it is complete, as Lua's `file:setvbuf`.

## seek {#WriteStream.seek}

A stream has no position: gives nothing and the error `ESPIPE`.

## fd {#WriteStream.fd}

The number of the stream: 1 for the output, 2 for the error output.

## isTTY {#WriteStream.isTTY}

Whether the stream is a terminal. When it is a pipe or a file (a program started with pipes, a service writing to its
log), only writing and ending work, with their events.

## writable {#WriteStream.writable}

Whether the stream can still be written to.

## cork {#WriteStream.cork}

Keeps the following writes back until `uncork`, then sends them as one, as Node's `writable.cork()` does: a frame
drawn in many small writes reaches the terminal at once, and the terminal does the work once. Corks nest, so a stream
corked twice needs two `uncork` calls. A kept write's callback runs once the write is sent. Nothing is sent on its
own: a program that corks must uncork, for example in a `finally` block, or in the next tick as Node suggests.

## uncork {#WriteStream.uncork}

Undoes one `cork`. The last one sends the kept writes, consecutive text as one write; `end` sends them too. An
`uncork` without a `cork` does nothing.

## writableCorked {#WriteStream.writableCorked}

How many `cork` calls are not undone yet: 0 when writes go out at once.

## end {#WriteStream.end}

Ends the stream, optionally after writing a last piece. The reader of a pipe sees the end; a terminal stays usable.

## columns {#WriteStream.columns}

The width of the terminal, in columns.

## rows {#WriteStream.rows}

The height of the terminal, in rows.

## cursorTo {#WriteStream.cursorTo}

Moves the cursor to a column, or to a column and a row.

## moveCursor {#WriteStream.moveCursor}

Moves the cursor by a number of columns and rows.

## clearLine {#WriteStream.clearLine}

Clears the cursor's line: left of the cursor, right of it, or all of it.

## clearScreenDown {#WriteStream.clearScreenDown}

Clears the screen from the cursor down.

## getWindowSize {#WriteStream.getWindowSize}

The size of the terminal: its columns and rows.

## hasColors {#WriteStream.hasColors}

Whether the terminal shows colours.

## getColorDepth {#WriteStream.getColorDepth}

How many bits of colour the terminal shows: 4 (16 colours) on a colour terminal, else 1.

## getPaletteColor {#WriteStream.getPaletteColor}

The colour one of the 16 palette entries shows on the device, as a red, green and blue value; nothing for a virtual
terminal. An extension of the computer.

## hasFramebuffer {#WriteStream.hasFramebuffer}

Whether the device can show pixels (see Drawing pixels on the [tty](../tty.md) page). An extension of the computer.

## openFramebuffer {#WriteStream.openFramebuffer}

Takes the device's display for drawing pixels. An extension of the computer.

## on {#WriteStream.on}

Calls a function for an event of the stream: `resize` when the terminal changes its size (a monitor that grew or
changed its text scale, a virtual terminal given a new size; the consoles of a computer's screen keep theirs). The
function belongs to the program that added it.

## addListener {#WriteStream.addListener}

The same as `on`.

## once {#WriteStream.once}

Like `on`, but only for the next time.

## off {#WriteStream.off}

Stops calling a function for an event.

## removeListener {#WriteStream.removeListener}

The same as `off`.

## removeAllListeners {#WriteStream.removeAllListeners}

Removes every function of an event, or of every event.

## emit {#WriteStream.emit}

Emits an event of the stream: calls its functions with the given values.

## listenerCount {#WriteStream.listenerCount}

How many functions listen for an event.

## write {#WriteStream.write}

Writes text or bytes. To a pipe it gives false when the pipe is full: the stream then emits `drain` once there is
room again.
