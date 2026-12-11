---
module: tty
class: TTY
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# TTY

<!-- seed -->
A TTY: `stdin` (what programs read; input() types into it), `stdout` / `stderr` (what programs write; for a virtual
TTY, readOutput() / readErrorOutput() read it).

## TTY {#TTY}

<!-- seed -->
A virtual TTY (not shown anywhere), default 51 × 19.

## stdin {#TTY.stdin}

<!-- seed -->


## stdout {#TTY.stdout}

<!-- seed -->


## stderr {#TTY.stderr}

<!-- seed -->


## handle {#TTY.handle}

<!-- seed -->
The native TTY.

## columns {#TTY.columns}

<!-- seed -->


## rows {#TTY.rows}

<!-- seed -->


## isRaw {#TTY.isRaw}

<!-- seed -->


## setRawMode {#TTY.setRawMode}

<!-- seed -->


## isColor {#TTY.isColor}

<!-- seed -->


## setSize {#TTY.setSize}

<!-- seed -->
Resize a virtual TTY.

## readOutput {#TTY.readOutput}

<!-- seed -->
What programs write to `stdout` (a virtual TTY): blocks until there is some; `undefined` once it ended.

## readErrorOutput {#TTY.readErrorOutput}

<!-- seed -->
What programs write to `stderr` (a virtual TTY).

## input {#TTY.input}

<!-- seed -->
Type into the TTY: the text passes its line discipline, as if typed.

## cursorColumn {#TTY.cursorColumn}

<!-- seed -->
The cursor column of the device showing this TTY (0 at the start of a line), or undefined for a virtual one.

## hasFramebuffer {#TTY.hasFramebuffer}

<!-- seed -->
Whether the device showing this TTY has a display to draw on directly (a screen console, a monitor).

## openFramebuffer {#TTY.openFramebuffer}

<!-- seed -->
Take the display of the device showing this TTY for direct drawing (#91); see Framebuffer.
