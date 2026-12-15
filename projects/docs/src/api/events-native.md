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

An advanced monitor was right-clicked. Gives the monitor, the column and row touched, and the pixel column and row on
its grid of 6 × 9 pixels per cell (all counted from 0; from 1 in Lua).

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

## player_attack {#player_attack}

The player carrying the pocket computer left-clicked: started to dig a block, attacked an entity, or swung into the air.
Gives the main hand's slot, the item's id (`null` for an empty hand), whether they sneak and the
[target](./player.md#PlayerTarget) (`null` for the air). Needs the player upgrade ([player events](./player.md#events)).

## player_burning {#player_burning}

The player carrying the pocket computer started or stopped burning. Gives whether they burn now. Needs the player
upgrade.

## player_damage {#player_damage}

The player carrying the pocket computer took damage. Gives the damage after armour in half hearts, the damage type
(`"minecraft:on_fire"`, …), the attacker's entity type (`null` without one; never a name) and the health left. Needs
the player upgrade.

## player_effect {#player_effect}

An effect of the player carrying the pocket computer was `"added"`, `"removed"` (also when it ran out) or `"changed"`
(another level, more time). Gives the effect, the change, its level from 0 and the ticks left (`-1` for ever, 0 when
removed). Needs the player upgrade.

## player_inventory {#player_inventory}

Items in the inventory of the player carrying the pocket computer changed: moved, dropped, picked up, used up. At most
once per tick, with the slots that changed. Needs the player upgrade.

## player_use {#player_use}

The player carrying the pocket computer right-clicked: a block, an entity, or the air with the item in their hand.
Gives the hand (`"main"` or `"off"`), its slot, the item's id (`null` for an empty hand), whether they sneak and the
[target](./player.md#PlayerTarget) (`null` for the air). One click gives one event. Needs the player upgrade.

## pocket_action {#pocket_action}

The player holding the pocket computer pressed an action key that a process registered
([`pocket.registerAction`](./pocket.md#registerAction)). Gives the action, 1 to 4, and the label of the registration it
went to.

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

## turtle_burner {#turtle_burner}

Something was put into the turtle's burner (by a player or `fillBurner`).

## turtle_burnt {#turtle_burnt}

A flame in the turtle's burner went out: everything it gives has come in. Gives the fuel (an item or fluid id), the
energy it gave in FE and where it came from (`"burner"`, or the side of the tank that fed it, `"left"` or `"right"`).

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

The files dropped onto the computer, as the `file_transfer` event carries them.

## TransferredFiles.getFiles {#TransferredFiles.getFiles}

Every file being transferred, each to be read like a file opened for reading.

## TransferredFile {#TransferredFile}

One dropped file, read like a file opened for reading in binary.

## TransferredFile.getName {#TransferredFile.getName}

The file's name.

## TransferredFile.read {#TransferredFile.read}

Reads from the file: the given number of bytes, or a single byte as a number when no count is given. Nothing at the end.

## TransferredFile.readAll {#TransferredFile.readAll}

Reads the rest of the file; nothing at the end.

## TransferredFile.readLine {#TransferredFile.readLine}

Reads the next line, without its line end unless asked to keep it; nothing at the end.

## TransferredFile.seek {#TransferredFile.seek}

Moves the reading position and gives the new one: relative to the start (`set`), to the current position (`cur`, the
default) or to the end (`end`).

## TransferredFile.close {#TransferredFile.close}

Closes it and frees what it holds; it cannot be read afterwards.

## HttpResponseHandle {#HttpResponseHandle}

The response of an HTTP request, as the `http_success` event carries it (and `http_failure`, when the server answered
with an error status): its status, its headers, and its body to be read like a file.

## HttpResponseHandle.getResponseCode {#HttpResponseHandle.getResponseCode}

The status of the response: its code and its reason phrase.

## HttpResponseHandle.getResponseHeaders {#HttpResponseHandle.getResponseHeaders}

The headers of the response, by name.

## HttpResponseHandle.read {#HttpResponseHandle.read}

Reads from the body: the given number of bytes, or a single byte as a number when no count is given. Nothing at the end.

## HttpResponseHandle.readAll {#HttpResponseHandle.readAll}

Reads the rest of the body; nothing at the end.

## HttpResponseHandle.readLine {#HttpResponseHandle.readLine}

Reads the next line, without its line end unless asked to keep it; nothing at the end.

## HttpResponseHandle.seek {#HttpResponseHandle.seek}

Moves the reading position and gives the new one: relative to the start (`set`), to the current position (`cur`, the
default) or to the end (`end`).

## HttpResponseHandle.close {#HttpResponseHandle.close}

Closes it and frees what it holds; it cannot be read afterwards.

## HttpStatus {#HttpStatus}

The status of an HTTP response.

- `code` (number): the status code, such as 200.
- `message` (string): the reason phrase, such as `OK`.

## WebsocketCloseStatus {#WebsocketCloseStatus}

How a websocket connection ended, as `getCloseStatus` gives it.

- `code` (number, optional): the close code; none if the connection was lost without one.
- `reason` (string, optional): the close reason, or why the connection was lost.

## WebsocketHandle {#WebsocketHandle}

An open websocket connection, as the `websocket_success` event carries it.

## WebsocketHandle.id {#WebsocketHandle.id}

The connection's id, as its events carry it.

## WebsocketHandle.receive {#WebsocketHandle.receive}

Waits for a message from the server, at most the given number of seconds if one is given. Gives the message and whether
it is binary, or why none arrived: the reason the connection closed, or `Timed out`. Fails if the connection was already
closed.

## WebsocketHandle.send {#WebsocketHandle.send}

Sends a message to the server: text, or binary data (also text sent as binary when asked to).

## WebsocketHandle.close {#WebsocketHandle.close}

Closes the connection: sends a close frame, with a code and reason if given, and waits for the server's answer.

## WebsocketHandle.getResponseHeaders {#WebsocketHandle.getResponseHeaders}

The headers of the server's handshake response, by name.

## WebsocketHandle.tryReceive {#WebsocketHandle.tryReceive}

The oldest received message kept for the connection, without waiting, or nothing. Messages are kept only for a
connection opened with the `queue` option (Lua's `websocket` does that); `receive` takes kept messages first too.

## WebsocketHandle.getCloseStatus {#WebsocketHandle.getCloseStatus}

How the connection ended, as its `websocket_closed` event says: the close code (none if the connection was lost)
and the reason. Nothing while the connection is open.
