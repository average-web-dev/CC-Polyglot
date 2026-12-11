---
module: "events:native"
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Native events

<!-- seed -->

## alarm {#alarm}

<!-- seed -->
An alarm set with system.setAlarm fired.

## computer_command {#computer_command}

<!-- seed -->
A command computer was sent arguments with /ccpolyglot queue: one event argument per word.

## console_show {#console_show}

<!-- seed -->
A virtual console of the screen became visible (Alt+1 \u2026 Alt+9 or screen.show).

## disk {#disk}

<!-- seed -->
A disk was inserted into a disk drive.

## disk_eject {#disk_eject}

<!-- seed -->
A disk was removed from a disk drive.

## file_transfer {#file_transfer}

<!-- seed -->
Files were dropped onto the computer's terminal.

## http_check {#http_check}

<!-- seed -->
The result of http.checkURL.

## http_failure {#http_failure}

<!-- seed -->
An HTTP request failed; response is set when the server answered with an error status.

## http_success {#http_success}

<!-- seed -->
An HTTP request succeeded.

## modem_message {#modem_message}

<!-- seed -->
A modem received a message on an open channel.

## monitor_resize {#monitor_resize}

<!-- seed -->
A monitor changed size.

## monitor_touch {#monitor_touch}

<!-- seed -->
An advanced monitor was right-clicked.

## peripheral {#peripheral}

<!-- seed -->
A device was attached: on a side, or reached through a wired network.

## peripheral_detach {#peripheral_detach}

<!-- seed -->
A device was detached.

## pipe_data {#pipe_data}

<!-- seed -->
Data read from a flowing TTY pipe (see setFlowing): the streams of the ROM's tty module turn it into their 'data' and 'end' events.

## pipe_drain {#pipe_drain}

<!-- seed -->
A full pipe drained below its capacity (or ended): its writers may go on.

## pipe_readable {#pipe_readable}

<!-- seed -->
A TTY pipe that a program is waiting on became readable (data, end of input or closed).

## redstone {#redstone}

<!-- seed -->
Fired when the redstone state on one of the computer's sides changes.

## speaker_audio_empty {#speaker_audio_empty}

<!-- seed -->
A speaker has room for more audio after playAudio filled its buffer.

## task_complete {#task_complete}

<!-- seed -->
A main-thread task finished: result is the task's value on success, or the error message on failure.

## terminate {#terminate}

<!-- seed -->
Ctrl+C was typed on a TTY in cooked mode (or the terminate button was pressed): the foreground program should stop.

## timer {#timer}

<!-- seed -->
A timer started with system.startTimer fired.

## tty_resize {#tty_resize}

<!-- seed -->
A TTY changed its size (a monitor that grew or changed its text scale, a virtual TTY given a new size).

## tty_suspend {#tty_suspend}

<!-- seed -->
Ctrl+Z was typed on a TTY in cooked mode: the foreground process group of the TTY should stop (SIGTSTP).

## turtle_inventory {#turtle_inventory}

<!-- seed -->
The turtle's inventory changed.

## turtle_tool_broken {#turtle_tool_broken}

<!-- seed -->
A tool equipped on the turtle broke while digging or attacking and was removed.

## unhandled_rejection {#unhandled_rejection}

<!-- seed -->
A promise was rejected without a handler, and no running thread owns it (a program's own unhandled rejections fail that program instead).

## websocket_closed {#websocket_closed}

<!-- seed -->
A websocket was closed: the server closed it, answered the close frame sent by close(), or did not answer it in time (code 1006); or the connection was lost (no code).

## websocket_failure {#websocket_failure}

<!-- seed -->
A websocket could not connect.

## websocket_message {#websocket_message}

<!-- seed -->
A websocket received a message: a text frame as a string (String), a binary frame as a Uint8Array (byte[]).

## websocket_success {#websocket_success}

<!-- seed -->
A websocket connected.
