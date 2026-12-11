<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# A to-do list
In this tutorial you write `todo`, a small tool for the shell that keeps a list of things to do:

```sh
./todo.js add Mine some iron
./todo.js add Build a furnace
./todo.js done 1
./todo.js list --all
./todo.js remind 5 Check the furnace &
```

It needs no devices, only a computer. Each step adds one thing and shows the whole program as it is then:

1. [The first program](first-program): a program, its arguments and its exit code.
2. [Keeping the list in a file](files): reading and writing files, errors with a `code`.
3. [Reminders](reminders): timers, events of the world, and when a program ends.
4. [A real command line](command-line): `defineCommand`, `--help`, <kbd>Tab</kbd> completion.
5. [Saving safely](storage): `storage`, a value that survives a crash, two programs at once.
6. [Settings](config): `config`, the `config` program.

Write the program with `edit todo.js` (`edit todo.lua` in Lua) and run it with `./todo.js` (`./todo.lua`); the
[guide](../../guide/programs) explains how programs work in general.
