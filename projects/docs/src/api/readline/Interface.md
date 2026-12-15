---
module: readline
class: Interface
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Interface

Reads lines from an input stream, one after the other, and emits each as a `line` event. On a terminal it shows a
prompt and lets the line be edited before it is accepted. Its other events: `close` (the input ended or the interface
was closed), `pause` and `resume`, `SIGINT` (Ctrl+C while someone listens for it; otherwise the program gets the
signal) and `history` (the history changed).

## Interface {#Interface}

Makes an interface, as `createInterface` does. It can be made without `new`, as in Node.js.

## question {#Interface.question}

Shows a question and reads one line as its answer. JavaScript gives the answer to a function or as a promise (which
fails with an abort error when the interface is closed meanwhile). In Lua the blocking form holds the program until
the answer is entered and gives no answer and an error at the end of input (code `EOF`) or on Ctrl+C in a program
that handles `SIGINT` (code `ABORT`); `readline/async`'s form waits in the task.

## input {#Interface.input}

The stream the interface reads from.

## output {#Interface.output}

The stream the interface writes its prompt and echo to, if any.

## terminal {#Interface.terminal}

Whether the interface edits lines as a terminal.

## line {#Interface.line}

The line being typed, as far as it is.

## cursor {#Interface.cursor}

The position of the cursor in the line being typed, counted from 0 (from 1 in Lua).

## history {#Interface.history}

The lines typed before, the newest first.

## historySize {#Interface.historySize}

How many lines the history keeps (0: none).

## historyIndex {#Interface.historyIndex}

Which line of the history is shown while browsing it, counted from 0 (from 1 in Lua); -1 (0 in Lua) for the line being typed.

## removeHistoryDuplicates {#Interface.removeHistoryDuplicates}

Whether a line already in the history is moved to its front instead of being kept twice.

## crlfDelay {#Interface.crlfDelay}

How long, in milliseconds, a line feed after a carriage return still counts as part of the same line end.

## tabSize {#Interface.tabSize}

The width of a tab in the line being typed.

## completer {#Interface.completer}

The function that suggests completions for Tab, if any.

## isCompletionEnabled {#Interface.isCompletionEnabled}

Whether Tab completes (a completer is given and the interface edits as a terminal).

## closed {#Interface.closed}

Whether the interface is closed.

## paused {#Interface.paused}

Whether the interface is paused.

## columns {#Interface.columns}

The width of the output terminal, in columns.

## setPrompt {#Interface.setPrompt}

Sets the prompt shown before the line.

## getPrompt {#Interface.getPrompt}

The prompt shown before the line.

## prompt {#Interface.prompt}

Shows the prompt and the line being typed, and resumes the interface if it is paused.

## pause {#Interface.pause}

Pauses the interface: it reads no input until resumed.

## resume {#Interface.resume}

Resumes reading input.

## write {#Interface.write}

Inserts text into the line as if it had been typed, or acts as if a key had been pressed.

## getCursorPos {#Interface.getCursorPos}

Where the cursor is on the screen relative to the start of the prompt, in rows and columns (the line may wrap).

## clearLine {#Interface.clearLine}

Leaves the line being typed below and starts a new, empty one, without emitting `line`.

## close {#Interface.close}

Closes the interface: gives the terminal back its normal mode, stops reading the input and emits `close`.

## on {#Interface.on}

Calls a function every time the interface emits an event (see above).

## addListener {#Interface.addListener}

The same as `on`.

## prependListener {#Interface.prependListener}

Like `on`, but the function comes before the functions already there.

## once {#Interface.once}

Like `on`, but only for the next time.

## prependOnceListener {#Interface.prependOnceListener}

Like `once`, but the function comes before the functions already there.

## off {#Interface.off}

Stops calling a function for an event.

## removeListener {#Interface.removeListener}

The same as `off`.

## removeAllListeners {#Interface.removeAllListeners}

Removes every function of an event, or of every event.

## emit {#Interface.emit}

Emits an event of the interface: calls its functions with the given values. Whether there were any.

## listenerCount {#Interface.listenerCount}

How many functions listen for an event.

## listeners {#Interface.listeners}

The functions that listen for an event.

## eventNames {#Interface.eventNames}

The events that have functions.

## setMaxListeners {#Interface.setMaxListeners}

Sets the listener limit (only stored).

## getMaxListeners {#Interface.getMaxListeners}

The listener limit.
