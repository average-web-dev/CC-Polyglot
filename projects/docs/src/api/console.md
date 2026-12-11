---
module: console
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# console

Messages for people: the program's output and its errors, formatted values, counters, timers and tables. The module
follows Node.js's `console`; it is also available as a global value, and writes to the standard output and error
output of the program that calls it. Other streams get a console of their own (`Console`).

### Formatting
The printing functions take any number of values. When the first is text, it may hold placeholders that the next
values fill: `%s` (text), `%d` and `%i` (numbers, integers), `%f` (a decimal number), `%j` (JSON), `%o` and `%O` (an
inspected value), `%c` (a style, ignored) and `%%` (a percent sign). The other values follow, separated by spaces;
values other than text are shown as `util.inspect` shows them, coloured on a colour terminal. Inside a group every line
is indented.

## log {#log}

Prints values to the standard output, formatted (see Formatting), followed by a line break.

## info {#info}

The same as `log`.

## debug {#debug}

The same as `log`.

## dirxml {#dirxml}

The same as `log`.

## warn {#warn}

Prints values to the standard error output, formatted like `log`.

## error {#error}

The same as `warn`.

## dir {#dir}

Prints one value to the standard output as `util.inspect` shows it, with the given inspection options, ignoring the
value's own way of showing itself.

## trace {#trace}

Prints `Trace`, the formatted values and the current call stack to the standard error output.

## assert {#assert}

Does nothing when a value is true. Otherwise prints `Assertion failed`, followed by the formatted messages, to the
standard error output. It does not throw.

## clear {#clear}

Clears the terminal and moves the cursor to the top left, when the standard output is a terminal.

## count {#count}

Counts how often it was called with a label (default `default`) and prints the label and the count.

## countReset {#countReset}

Sets the count of a label back to zero. A label that was never counted gives a warning.

## group {#group}

Indents everything printed afterwards by two more spaces, until `groupEnd`. Values given are printed first, as a
heading of the group.

## groupCollapsed {#groupCollapsed}

The same as `group`: a terminal cannot collapse a group.

## groupEnd {#groupEnd}

Ends the innermost group: what is printed afterwards is indented by two spaces less.

## time {#time}

Starts a timer with a label (default `default`). A label that already runs gives a warning.

## timeEnd {#timeEnd}

Stops a timer and prints its label and the time since it started (in milliseconds, seconds or minutes, as fits). A
label that does not run gives a warning.

## timeLog {#timeLog}

Prints the label and the time of a running timer, followed by the values given, without stopping it.

## table {#table}

Prints a list or an object, a map or a set, as a table drawn with characters: a row per entry, a column per property
of the entries (or only the properties asked for). A value that is neither is printed as `log` prints it.

## ConsoleOptions {#ConsoleOptions}

Where a new console writes and how.

- `stdout` (writable stream): where logs go.
- `stderr` (writable stream, optional): where warnings and errors go; `stdout` if not given.
- `ignoreErrors` (boolean, optional): ignore errors of the streams when writing; on if not given.
- `inspectOptions` (inspect options, optional): how values are shown (see `util.inspect`); by default lines break at
  the stream's width.
- `colorMode` (boolean or `auto`, optional): whether values are shown in colour: `auto` (the default) on a terminal
  that has colours, or always or never. A colour setting in `inspectOptions` wins.
- `groupIndentation` (number, optional): the spaces added for each open group; 2 if not given.
