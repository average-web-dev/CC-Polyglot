---
module: tty
class: ReadStream
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# ReadStream

<!-- seed -->
A tty.ReadStream: what programs read from a TTY.

## ReadStream {#ReadStream}

<!-- seed -->


## setFlowing {#ReadStream.setFlowing}

<!-- seed -->
Set readableFlowing directly (job control: a fresh stdin for a program).

## discard {#ReadStream.discard}

<!-- seed -->
Drop what was typed but not read yet.

## readSync {#ReadStream.readSync}

<!-- seed -->
Wait until input is available and return it (keys as with 'data'), or `undefined` at end of input.

## readRawSync {#ReadStream.readRawSync}

<!-- seed -->
Like readSync, but keys as the terminal reported them (kitty sequences included), for decoders like Term.

## setKeyboardProtocol {#ReadStream.setKeyboardProtocol}

<!-- seed -->
How the terminal reports keys in raw mode: 'kitty' (the default) every key with its presses, repeats and
releases, 'legacy' only presses. 'data' and readSync look the same either way.

## getKeyboardProtocol {#ReadStream.getKeyboardProtocol}

<!-- seed -->


## removeListenersOf {#ReadStream.removeListenersOf}

<!-- seed -->
Remove the stream listeners added by `owner`.

## fd {#ReadStream.fd}

<!-- seed -->


## isTTY {#ReadStream.isTTY}

<!-- seed -->
False when stdin is a pipe or empty (stdio 'pipe' / 'ignore', a service): 'data' / 'end' and pause / resume work,
the terminal parts (setRawMode, isRaw, keys, mouse, paste) are missing, as for a Node process.

## readable {#ReadStream.readable}

<!-- seed -->


## isRaw {#ReadStream.isRaw}

<!-- seed -->


## isMousePixels {#ReadStream.isMousePixels}

<!-- seed -->
Whether the terminal reports the mouse in pixels (`CSI.mouse(true, { pixels: true })`): x / y of 'mouse' events
are then pixels (`event.pixels`). False for a pipe.

## readableFlowing {#ReadStream.readableFlowing}

<!-- seed -->
null until someone reads, true while flowing, false once paused.

## setRawMode {#ReadStream.setRawMode}

<!-- seed -->


## pause {#ReadStream.pause}

<!-- seed -->


## resume {#ReadStream.resume}

<!-- seed -->


## isPaused {#ReadStream.isPaused}

<!-- seed -->


## setEncoding {#ReadStream.setEncoding}

<!-- seed -->
Data is always delivered as strings; accepted for compatibility.

## ref {#ReadStream.ref}

<!-- seed -->


## unref {#ReadStream.unref}

<!-- seed -->


## on {#ReadStream.on}

<!-- seed -->


## addListener {#ReadStream.addListener}

<!-- seed -->


## once {#ReadStream.once}

<!-- seed -->


## off {#ReadStream.off}

<!-- seed -->


## removeListener {#ReadStream.removeListener}

<!-- seed -->


## removeAllListeners {#ReadStream.removeAllListeners}

<!-- seed -->
Removes the listeners added by the running program (a program cannot remove the shell's).

## emit {#ReadStream.emit}

<!-- seed -->


## listenerCount {#ReadStream.listenerCount}

<!-- seed -->

