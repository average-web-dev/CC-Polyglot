---
module: tty
class: ReadStream
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# ReadStream

The input stream of a terminal: what a program reads. In normal mode it hands over whole lines, edited on the
terminal; in raw mode every key at once, as key events. Text typed while nobody reads stays in the terminal.

## ReadStream {#ReadStream}

Makes the input stream of a terminal.

### In Lua

In Lua the stream is a Lua file, as `io.stdin` is (it is `process.stdin`): `read` and `lines` read it in Lua's
formats, and a read waits in the calling task while the program's other tasks go on (outside a task it blocks the
program). Its keys, mouse reports and pastes come as events instead once a listener for them is added: while one is
there the stream is in event mode, and a read is a mistake that raises an error. There are no `data` and `end`
events and no pausing: what nobody reads stays in the terminal.

## read {#ReadStream.read}

Reads in Lua's formats: a line (the default), a line with its newline, a number, everything up to the end, or a number
of bytes. Gives nothing for the first format that finds nothing at the end of the input, as Lua's `file:read`.

## lines {#ReadStream.lines}

Goes through the input line by line (or in the formats given) until its end, as Lua's `file:lines`.

## seek {#ReadStream.seek}

A stream has no position: gives nothing and the error `ESPIPE`, as Lua's standard files do on a pipe.

## close {#ReadStream.close}

Stops reading: nothing more is read and the program's listeners go. A pipe ends for its writer too.

## setFlowing {#ReadStream.setFlowing}

Sets directly whether the stream hands over its input as it arrives, for job control (a fresh input stream for a
program).

## discard {#ReadStream.discard}

Throws away what was typed but not read yet.

## readSync {#ReadStream.readSync}

Waits until there is input and gives it (keys as the stream's data gives them); nothing at the end of the input.

## readRawSync {#ReadStream.readRawSync}

Like `readSync`, but keys as the terminal reported them, escape codes included, for programs that decode them
themselves.

## setKeyboardProtocol {#ReadStream.setKeyboardProtocol}

How the terminal reports keys in raw mode: every key with its presses, repeats and releases (`kitty`, the default) or
only presses (`legacy`). The stream's data and `readSync` look the same either way.

## getKeyboardProtocol {#ReadStream.getKeyboardProtocol}

How the terminal reports keys in raw mode.

## removeListenersOf {#ReadStream.removeListenersOf}

Removes the functions that one program added to the stream.

## fd {#ReadStream.fd}

The number of the stream: 0.

## isTTY {#ReadStream.isTTY}

Whether the stream is a terminal. When it is a pipe or empty (a program started with pipes, a service), reading, the
end of the input, pausing and resuming work, and the terminal's parts (raw mode, keys, the mouse, pastes) are
missing.

## readable {#ReadStream.readable}

Whether the stream can still be read.

## isRaw {#ReadStream.isRaw}

Whether the terminal is in raw mode.

## isMousePixels {#ReadStream.isMousePixels}

Whether the terminal reports the mouse in pixels; false for a pipe.

## readableFlowing {#ReadStream.readableFlowing}

Whether the stream hands over its input as it arrives: unset until someone reads, then on while flowing and off once
paused.

## setRawMode {#ReadStream.setRawMode}

Switches raw mode on or off. The program's end switches it off again.

## pause {#ReadStream.pause}

Stops handing over input; what is typed meanwhile waits in the terminal.

## resume {#ReadStream.resume}

Hands over input again. A flowing input stream keeps the program alive.

## isPaused {#ReadStream.isPaused}

Whether the stream is paused.

## setEncoding {#ReadStream.setEncoding}

Accepted for compatibility: input is always text.

## ref {#ReadStream.ref}

Lets a flowing stream keep the program alive again.

## unref {#ReadStream.unref}

Lets the program end even while the stream flows.

## on {#ReadStream.on}

Calls a function for every event of the stream: its data, its end, and on a terminal key presses and releases,
pastes and mouse events.

## addListener {#ReadStream.addListener}

The same as `on`.

## once {#ReadStream.once}

Like `on`, but only for the next time.

## off {#ReadStream.off}

Stops calling a function for an event.

## removeListener {#ReadStream.removeListener}

The same as `off`.

## removeAllListeners {#ReadStream.removeAllListeners}

Removes the functions the calling program added, for an event or all events. A program cannot remove those of the
shell.

## emit {#ReadStream.emit}

Emits an event of the stream: calls its functions with the given values.

## listenerCount {#ReadStream.listenerCount}

How many functions listen for an event.
