---
title: Getting started
description: "Your first steps on a CC: Polyglot computer: the shell, the built-in help, and a first program."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Getting started
CC: Polyglot adds computers to Minecraft that you program in JavaScript or TypeScript. This page walks you through
your first minutes with one.

## The shell
Place a computer and right-click it. It boots and shows a prompt: this is `bash`, a shell like the one on Linux. Type a
command and press <kbd>Enter</kbd>:

```sh
ls /rom/os/bin
```

lists most of the programs the computer comes with (more are in `/rom/bin` and `/rom/games`; `programs` lists them
all). A few to start with:

| Command | What it does |
|---|---|
| `programs` | Lists every program the shell can run. |
| `help` | Lists the shell's own commands (`cd`, `jobs`, `history`, …). |
| `man <name>` | The manual of a program (`man ls`) or a module (`man fs`). |
| `ls`, `cd`, `cat`, `cp`, `mv`, `rm`, `mkdir` | Work with files, as on Linux. |
| `vi`, `edit` | Edit a file. |
| `js` | Try out JavaScript line by line. |
| `hello`, `worm`, `paint` | A greeting, a game, a paint program. |

<kbd>Tab</kbd> completes program names, files and options; <kbd>↑</kbd> brings back earlier commands; every program
explains itself with `--help`. More in [Using the shell](shell.md).

## A first program
Open a new file with `edit hello.js` (or `vi hello.js`, if you know vi) and type:

```js
const name = process.argv[2] ?? 'world';
console.log(`Hello, ${name}!`);
```

Save with <kbd>Ctrl</kbd>+<kbd>S</kbd>, leave with <kbd>Ctrl</kbd>+<kbd>Q</kbd>, and run it:

```sh
./hello.js
./hello.js Steve
```

Programs are plain JavaScript files, with the modules and APIs of [Node.js](https://nodejs.org/) where it makes sense:
`console.log`, `process.argv`, `fs.readFileSync`, `setTimeout`, `fetch`, … On top of that come the computer's own
modules: `turtle`, `peripheral`, `redstone`, `term` and more. [Writing programs](programs.md) shows how a program is
put together.

## Next steps
- [Tutorials](../tutorials/): build a whole program step by step, starting with [a to-do list](../tutorials/todo/).
- [Writing programs](programs.md): arguments, input and output, events, ending a program.
- [Modules](modules.md): the computer's modules and your own.
- [Turtles](turtles.md): robots that dig, build and craft.
- [Writing programs in your editor](editor.md): write in VS Code or another editor, in TypeScript, with types and
  documentation for every module.
