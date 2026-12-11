---
module: console
class: Console
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Console

A console writing to streams of the program's choice instead of its standard output and error output. Its functions
do what the [console module's](../console.md) do, on its own streams, with its own counters, timers and groups.

## Console {#Console}

Makes a console from an output stream and an optional error stream (else the output stream for both), or from
options: the streams, whether write errors are ignored (the default), the colour mode (automatic: colours on a colour
terminal; or always or never), the indentation of groups and the inspection options for values. It can be made
without `new`, as in Node.js.

## log {#Console.log}

Prints values to the console's output stream, formatted; see [`console.log`](../console.md#log).

## info {#Console.info}

The same as `log`.

## debug {#Console.debug}

The same as `log`.

## dirxml {#Console.dirxml}

The same as `log`.

## warn {#Console.warn}

Prints values to the console's error stream, formatted; see [`console.warn`](../console.md#warn).

## error {#Console.error}

The same as `warn`.

## dir {#Console.dir}

Prints one inspected value to the output stream; see [`console.dir`](../console.md#dir).

## trace {#Console.trace}

Prints the values and the call stack to the error stream; see [`console.trace`](../console.md#trace).

## assert {#Console.assert}

Prints `Assertion failed` and the messages to the error stream when a value is false; see
[`console.assert`](../console.md#assert).

## clear {#Console.clear}

Clears the terminal when the output stream is one; see [`console.clear`](../console.md#clear).

## count {#Console.count}

Counts the calls with a label and prints the count; see [`console.count`](../console.md#count).

## countReset {#Console.countReset}

Sets the count of a label back to zero.

## group {#Console.group}

Indents what the console prints afterwards, until `groupEnd`; see [`console.group`](../console.md#group).

## groupCollapsed {#Console.groupCollapsed}

The same as `group`.

## groupEnd {#Console.groupEnd}

Ends the innermost group.

## time {#Console.time}

Starts a timer with a label; see [`console.time`](../console.md#time).

## timeEnd {#Console.timeEnd}

Stops a timer and prints the time it ran.

## timeLog {#Console.timeLog}

Prints the time of a running timer without stopping it.

## table {#Console.table}

Prints a list or an object as a table; see [`console.table`](../console.md#table).
