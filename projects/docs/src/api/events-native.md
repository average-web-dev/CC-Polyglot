---
module: "events:native"
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Native events

The events the computer and its devices put on the [`system` event bus](./system.md#on). A program listens to them by
name and gets their values as the listener's arguments. Most are also told in a friendlier form by a module: a
device's arrival by `peripheral`, a TTY's input and size by the `tty` streams, HTTP by `fetch`, so a program rarely
needs the raw event. The ROM's own libraries use these.

## alarm {#alarm}

An alarm set with `system` rang. Gives the alarm's id.

## computer_command {#computer_command}

A command computer was sent words with `/ccpolyglot queue`. Gives the words, one argument each.

## console_show {#console_show}

A virtual console of the screen became visible (Alt+1 to Alt+9, or the `screen` module). Gives the console, counted
from 0.

## disk {#disk}

A disk was put into a disk drive. Gives the drive.

## disk_eject {#disk_eject}

A disk was taken out of a disk drive. Gives the drive.

## file_transfer {#file_transfer}

Files were dropped onto the computer's terminal. Gives the files, to be read and closed.

## http_check {#http_check}

The answer to a check of a URL against the server's rules for HTTP. Gives the URL, whether it is allowed and, if not,
why.

## http_failure {#http_failure}

An HTTP request failed. Gives the request's id, the URL, the reason and, when the server answered with an error status,
its response.

## http_success {#http_success}

An HTTP request succeeded. Gives the request's id, the URL and the response.

## modem_message {#modem_message}

A modem received a message on a channel it has open. Gives the modem, the channel, the reply channel, the message and
the distance to the sender (nothing for a sender in another dimension).

## monitor_resize {#monitor_resize}

A monitor changed its size. Gives the monitor.

## monitor_touch {#monitor_touch}

An advanced monitor was right-clicked. Gives the monitor, the column and row touched (counted from 1), and the pixel
column and row on its grid of 6 × 9 pixels per cell (counted from 0).

## peripheral {#peripheral}

A device was attached: on a side, or through a wired network. Gives the device's id.

## peripheral_detach {#peripheral_detach}

A device was detached. Gives the device's id.

## pipe_data {#pipe_data}

Text was read from a pipe that flows on its own (a TTY's input). Gives the pipe, the text (nothing at the end of
input) and the TTY it belongs to, if any. The `tty` streams turn it into their `data` and `end` events.

## pipe_drain {#pipe_drain}

A full pipe has room again (or ended): its writers may go on. Gives the pipe.

## pipe_readable {#pipe_readable}

A pipe a program waits on can be read: it has data, its input ended or it was closed. Gives the pipe.

## redstone {#redstone}

A redstone input of the computer changed. Gives the side and the new strength.

## speaker_audio_empty {#speaker_audio_empty}

A speaker has room for more audio. Gives the speaker.

## task_complete {#task_complete}

A task done on the server's main thread finished. Gives the task's id, whether it succeeded, and its result or the
error message.

## terminate {#terminate}

Ctrl+C was typed on a TTY that is not in raw mode, or the terminate button was pressed: the program in the foreground
should stop. Gives the TTY (the visible console), or 0 for every program.

## timer {#timer}

A timer started with `system` fired. Gives the timer's id.

## tty_resize {#tty_resize}

A TTY changed its size (a monitor that grew or changed its text scale, a virtual TTY given a new size). Gives the TTY.

## tty_suspend {#tty_suspend}

Ctrl+Z was typed on a TTY that is not in raw mode: the TTY's foreground process group should stop. Gives the TTY.

## turtle_inventory {#turtle_inventory}

The turtle's inventory changed.

## turtle_tool_broken {#turtle_tool_broken}

A tool equipped on the turtle broke while digging or attacking and was removed. Gives the side (left or right) and the
tool's item id.

## unhandled_rejection {#unhandled_rejection}

A promise was rejected without a handler and no running program owns it. Gives the error. (A program's own unhandled
rejections end that program instead.)

## websocket_closed {#websocket_closed}

A WebSocket closed: the server closed it, it answered the close frame sent to it, it did not answer in time (code 1006),
or the connection was lost (no code). Gives the connection's id, the URL, the reason and the code.

## websocket_failure {#websocket_failure}

A WebSocket could not connect. Gives the connection's id, the URL and the reason.

## websocket_message {#websocket_message}

A WebSocket received a message. Gives the connection's id, the URL, the message (text, or bytes for a binary frame) and
whether it was binary.

## websocket_success {#websocket_success}

A WebSocket connected. Gives the connection's id, the URL and the connection.

## TransferredFiles {#TransferredFiles}

<!-- seed -->


## TransferredFiles.getFiles {#TransferredFiles.getFiles}

<!-- seed -->
All the files that are being transferred to this computer.

## TransferredFile {#TransferredFile}

<!-- seed -->


## TransferredFile.getName {#TransferredFile.getName}

<!-- seed -->
Get the name of this file being transferred.

## TransferredFile.read {#TransferredFile.read}

<!-- seed -->
Read a number of bytes from this file.

## TransferredFile.readAll {#TransferredFile.readAll}

<!-- seed -->
Read the remainder of the file.

## TransferredFile.readLine {#TransferredFile.readLine}

<!-- seed -->
Read a line from the file.

## TransferredFile.seek {#TransferredFile.seek}

<!-- seed -->
Seek to a new position within the file, changing where bytes are written to.

## TransferredFile.close {#TransferredFile.close}

<!-- seed -->
Close this file, freeing any resources it uses.

## HttpResponseHandle {#HttpResponseHandle}

<!-- seed -->


## HttpResponseHandle.getResponseCode {#HttpResponseHandle.getResponseCode}

<!-- seed -->
Returns the response code and response message returned by the server.

## HttpResponseHandle.getResponseHeaders {#HttpResponseHandle.getResponseHeaders}

<!-- seed -->
Get an object containing the response's headers, in a format similar to that required by HTTPAPI.request.

## HttpResponseHandle.read {#HttpResponseHandle.read}

<!-- seed -->
Read a number of bytes from this file.

## HttpResponseHandle.readAll {#HttpResponseHandle.readAll}

<!-- seed -->
Read the remainder of the file.

## HttpResponseHandle.readLine {#HttpResponseHandle.readLine}

<!-- seed -->
Read a line from the file.

## HttpResponseHandle.seek {#HttpResponseHandle.seek}

<!-- seed -->
Seek to a new position within the file, changing where bytes are written to.

## HttpResponseHandle.close {#HttpResponseHandle.close}

<!-- seed -->
Close this file, freeing any resources it uses.

## HttpStatus {#HttpStatus}

<!-- seed -->
The HTTP status code and reason phrase of a response.

- `code` (number): The status code, e.g. 200.
- `message` (string): The reason phrase, e.g. "OK".

## WebsocketHandle {#WebsocketHandle}

<!-- seed -->


## WebsocketHandle.id {#WebsocketHandle.id}

<!-- seed -->


## WebsocketHandle.receive {#WebsocketHandle.receive}

<!-- seed -->
Wait for a message from the server.

## WebsocketHandle.send {#WebsocketHandle.send}

<!-- seed -->
Send a websocket message to the connected server.

## WebsocketHandle.close {#WebsocketHandle.close}

<!-- seed -->
Close this websocket: send a close frame to the server and wait for its answer.

## WebsocketHandle.getResponseHeaders {#WebsocketHandle.getResponseHeaders}

<!-- seed -->
Get an object containing the headers from the handshake response, in a format similar to that required by HTTPAPI.request.
