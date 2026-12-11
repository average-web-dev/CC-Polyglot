---
module: console
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# console

<!-- seed -->
Node's console: the global `console` (also `require('console')`).

- `log`, `info`, `debug` write to stdout; `error`, `warn`, `trace` to stderr. Arguments are formatted like
  `util.format` (`%s`, `%d`, `%o`, …; objects with `util.inspect`, coloured on a colour terminal).
- `table(data)`, `dir(object)`, `assert(value, ...message)`, `count(label)`, `time(label)` / `timeEnd(label)`,
  `group()` / `groupEnd()`.
- `new console.Console(stdout, stderr?)` writes to other streams.

## log {#log}

<!-- seed -->
Print to stdout, formatted like util.format (`%s %d %i %f %j %o %O %c %%`).

## info {#info}

<!-- seed -->


## debug {#debug}

<!-- seed -->


## dirxml {#dirxml}

<!-- seed -->


## warn {#warn}

<!-- seed -->
Print to stderr (red on colour terminals).

## error {#error}

<!-- seed -->


## dir {#dir}

<!-- seed -->
Print util.inspect(object, options) to stdout.

## trace {#trace}

<!-- seed -->
Print "Trace: message" and the current stack to stderr.

## assert {#assert}

<!-- seed -->
Print "Assertion failed[: …]" to stderr unless `value` is truthy.

## clear {#clear}

<!-- seed -->
Clear the terminal and move the cursor to the top left.

## count {#count}

<!-- seed -->


## countReset {#countReset}

<!-- seed -->


## group {#group}

<!-- seed -->


## groupCollapsed {#groupCollapsed}

<!-- seed -->


## groupEnd {#groupEnd}

<!-- seed -->


## time {#time}

<!-- seed -->


## timeEnd {#timeEnd}

<!-- seed -->


## timeLog {#timeLog}

<!-- seed -->


## table {#table}

<!-- seed -->
Print an array or object (or Map/Set) as a table, drawn with ASCII characters.
