---
module: readline
class: Interface
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Interface

<!-- seed -->

## Interface {#Interface}

<!-- seed -->


## question {#Interface.question}

<!-- seed -->
Show `query` and read one line. Without a callback this **blocks** the calling thread and returns the answer
(throws an AbortError if the interface is closed meanwhile); with one it returns at once, as in Node.

The callback overloads come first: a function is also an `object`, so `question(query, callback)` would
otherwise resolve to the blocking overload (returning `string`, with an untyped callback parameter).

## input {#Interface.input}

<!-- seed -->


## output {#Interface.output}

<!-- seed -->


## terminal {#Interface.terminal}

<!-- seed -->


## line {#Interface.line}

<!-- seed -->
The line being edited.

## cursor {#Interface.cursor}

<!-- seed -->
Cursor position within `line`.

## history {#Interface.history}

<!-- seed -->
Past lines, newest first.

## historySize {#Interface.historySize}

<!-- seed -->


## historyIndex {#Interface.historyIndex}

<!-- seed -->


## removeHistoryDuplicates {#Interface.removeHistoryDuplicates}

<!-- seed -->


## crlfDelay {#Interface.crlfDelay}

<!-- seed -->


## tabSize {#Interface.tabSize}

<!-- seed -->


## completer {#Interface.completer}

<!-- seed -->


## isCompletionEnabled {#Interface.isCompletionEnabled}

<!-- seed -->


## closed {#Interface.closed}

<!-- seed -->


## paused {#Interface.paused}

<!-- seed -->


## columns {#Interface.columns}

<!-- seed -->


## setPrompt {#Interface.setPrompt}

<!-- seed -->


## getPrompt {#Interface.getPrompt}

<!-- seed -->


## prompt {#Interface.prompt}

<!-- seed -->
Show the prompt (and the line being edited); resumes a paused interface.

## pause {#Interface.pause}

<!-- seed -->
Pause input; a paused interface ignores input.

## resume {#Interface.resume}

<!-- seed -->


## write {#Interface.write}

<!-- seed -->
Insert `data` as if typed, or simulate a key (`rl.write(null, { ctrlKey: true, code: Key.KEY_U })`).

## getCursorPos {#Interface.getCursorPos}

<!-- seed -->


## clearLine {#Interface.clearLine}

<!-- seed -->
Move below the line being edited and start a new, empty one (without emitting 'line').

## close {#Interface.close}

<!-- seed -->
Close: restores cooked mode, removes the input listeners, emits 'close'.

## on {#Interface.on}

<!-- seed -->


## addListener {#Interface.addListener}

<!-- seed -->


## prependListener {#Interface.prependListener}

<!-- seed -->


## once {#Interface.once}

<!-- seed -->


## prependOnceListener {#Interface.prependOnceListener}

<!-- seed -->


## off {#Interface.off}

<!-- seed -->


## removeListener {#Interface.removeListener}

<!-- seed -->


## removeAllListeners {#Interface.removeAllListeners}

<!-- seed -->


## emit {#Interface.emit}

<!-- seed -->


## listenerCount {#Interface.listenerCount}

<!-- seed -->


## listeners {#Interface.listeners}

<!-- seed -->


## eventNames {#Interface.eventNames}

<!-- seed -->


## setMaxListeners {#Interface.setMaxListeners}

<!-- seed -->


## getMaxListeners {#Interface.getMaxListeners}

<!-- seed -->

