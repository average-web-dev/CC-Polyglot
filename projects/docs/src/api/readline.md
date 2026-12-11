---
module: readline
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# readline

Reading text line by line: from a terminal, with editing, a history and completion, or from a pipe or a file. The
module follows Node.js's `readline`. An interface (`Interface`) reads the lines; a few functions move the cursor of a
terminal stream.

On a terminal, the line being typed can be edited: the arrow keys, Home and End, deleting, Ctrl+U to clear the line,
the history with Up and Down, and Tab for completion when a completer is given.

## createInterface {#createInterface}

Makes an interface that reads lines from an input stream and shows its prompt and echo on an output stream. Options:
the input and output, whether it edits lines as a terminal (by default when the output is a terminal), a completer
(which suggests completions for the text before the cursor), a first history, the history's size (30; 0 turns it off),
whether repeated lines are kept in it once, the prompt (`> `), how long a line feed after a carriage return still
belongs to it, and the width of a tab.

## cursorTo {#cursorTo}

Moves the cursor of a terminal stream to a column, or to a column and a row.

## moveCursor {#moveCursor}

Moves the cursor of a terminal stream by a number of columns and rows from where it is.

## clearLine {#clearLine}

Clears the line of a terminal stream the cursor is on: left of the cursor, right of it, or all of it.

## clearScreenDown {#clearScreenDown}

Clears a terminal stream from the cursor to the end of the screen.

## promises {#promises}

The promise flavour of the module, also available as `readline/promises`: its interfaces' `question` gives a promise of
the answer.

## InterfaceOptions {#InterfaceOptions}

<!-- seed -->
- `input` (`ReadableInput`)
- `output` (`Writable | null`, optional)
- `completer` (`Completer`, optional)
- `terminal` (boolean, optional): Edit lines on a terminal (key presses, raw mode); default: `output.isTTY`.
- `history` (list of strings, optional): Initial history, newest first.
- `historySize` (number, optional): Maximum history length (default 30; 0 disables history).
- `removeHistoryDuplicates` (boolean, optional)
- `prompt` (string, optional): Default "> ".
- `crlfDelay` (number, optional)
- `tabSize` (number, optional)

## CursorPos {#CursorPos}

<!-- seed -->
- `rows` (number)
- `cols` (number)
