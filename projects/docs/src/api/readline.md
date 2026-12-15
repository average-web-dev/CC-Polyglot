---
module: readline
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# readline {#module}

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

## readline {#readline}

In Lua: reads one line from the program's standard input, edited on its standard output as on a terminal (the keys
above, the history, Tab completion), and gives it without its line ending. The blocking form holds the program until
the line is entered; `readline/async`'s form waits in the task while the program's other tasks go on. At the end of
input (Ctrl+D on an empty line) it gives no line and an error with the code `EOF`; Ctrl+C gives the code `ABORT` in a
program that handles `SIGINT`, and ends any other program as from a terminal.

## addHistory {#addHistory}

In Lua: adds a line to the history `readline` uses when it is given none of its own. An empty line, or the newest
line again, is not added.

## history {#history}

In Lua: a copy of the history `readline` uses when it is given none of its own, newest first (at most 100 lines).

## cursorTo {#cursorTo}

Moves the cursor of a terminal stream to a column, or to a column and a row, counted from 0 (from 1 in Lua).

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

How a new interface reads lines.

- `input` (readable stream): where the lines come from.
- `output` (writable stream, optional): where the prompt and the echo go; none if not given.
- `completer` (function, optional): suggests completions for the text before the cursor when Tab is pressed (in Lua it
returns the candidates and the text they complete as two values).
- `terminal` (boolean, optional): edit lines as on a terminal (keys, raw mode); on when the output is a terminal.
- `history` (list of strings, optional): the history to start with, newest first.
- `historySize` (number, optional): the most lines kept in the history; 30 if not given, 0 turns it off.
- `removeHistoryDuplicates` (boolean, optional): keep a repeated line only once in the history.
- `prompt` (string, optional): the prompt; `> ` if not given.
- `crlfDelay` (number, optional): how long, in milliseconds, a line feed after a carriage return still belongs to the
  same line end.
- `tabSize` (number, optional): the width of a tab in columns; 8 if not given.

## ReadlineOptions {#ReadlineOptions}

In Lua: how `readline` reads a line.

- `history` (list of strings or string, optional): the history, newest first, which the line read is added to; or the
  name of a `storage` journal, for a history that lasts across runs (its newest 100 lines). Without it, `readline`'s
  own history (`history`).
- `complete` (function, optional): suggests completions when Tab is pressed: it gets the line and returns the
  candidates, and the part of the line they complete (all of it if not given).
- `default` (string, optional): the text the line starts with.

## CursorPos {#CursorPos}

Where the cursor is in the text being edited, counted from the start of the prompt.

- `rows` (number): the row, counted from 0 (from 1 in Lua).
- `cols` (number): the column, counted from 0 (from 1 in Lua).
