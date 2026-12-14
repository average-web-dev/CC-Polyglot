---
title: Using the shell
description: "bash on the computer: running programs, pipes and redirects, jobs, consoles, services."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Using the shell
The prompt a computer shows is `bash`, a shell like the one on Linux. If you know a Linux shell, most of it works as
you expect; this page shows the main parts.

## Running programs
A word without a `/` is looked up in the directories of the variable `PATH` (`echo $PATH`): the computer's programs in
`/rom/os/bin` and `/rom/bin`, the games in `/rom/games`, and on a turtle or pocket computer the programs of that device.
A word with a `/` is a file: `./hello.js`, `/programs/farm.js` (the `.js` may be left out).

`which ls` says where a program is, `programs` lists them all, `help` lists the shell's own commands (`cd`, `export`,
`alias`, `jobs`, `history`, …). `man <name>` shows the manual of a program, `<program> --help` a summary of its options.

Words are split, quoted and expanded as in bash: `'single quotes'` and `"double quotes"`, variables (`$HOME`,
`${name}`), `~`, and globs (`*.js`, `logs/*.txt`). Variables are set with `name=value` and passed on to programs with
`export name=value`.

## Pipes and redirects
`|` sends the output of one program into the next, `>` writes it to a file, `>>` appends, `<` reads a file as the input,
`2>` redirects the errors:

```sh
ls /rom/os/bin | grep s | wc -l
grep -rn TODO /programs > todo.txt
sort < names.txt | uniq
```

`a && b` runs `b` only when `a` succeeded, `a || b` only when it failed, `a; b` one after the other.

## Jobs
<kbd>Ctrl</kbd>+<kbd>C</kbd> stops the program in front. <kbd>Ctrl</kbd>+<kbd>Z</kbd> pauses it and gives you the
prompt back; `fg` continues it in front, `bg` in the background. A command with `&` at the end starts in the
background right away. `jobs` lists them, `kill %1` ends one.

## Consoles
An advanced computer's screen has several consoles (4 unless the server sets another number), each with a shell of
its own: <kbd>Alt</kbd>+<kbd>1</kbd>, <kbd>Alt</kbd>+<kbd>2</kbd>, … switch between them (or `chvt 2`). A program that runs long in one console leaves the
others free. A normal computer has one console.

## Keyboard
Keys follow your keyboard layout. A character your layout composes, such as <kbd>AltGr</kbd>+<kbd>Q</kbd> = `@` on a
German keyboard, is typed as it is; <kbd>Alt</kbd> with a key that types its own character, such as
<kbd>Alt</kbd>+<kbd>B</kbd> (a word back in the shell), is a shortcut. On macOS the <kbd>Option</kbd> keys compose a
character with every key (<kbd>Option</kbd>+<kbd>B</kbd> = `∫`), so they have no Alt shortcuts unless you make one or
both of them Alt: `macos_option_as_alt` in `config/cc_polyglot-client.toml` (`none`, `left`, `right` or `both`; the
default is `none`), as in kitty or Alacritty. An Option key used as Alt no longer types characters such as `@`, so a
German keyboard keeps one of them for that.

## Services
Programs that should run all the time, from the moment the computer boots, are *services*. `systemctl` starts and stops
them, `systemctl enable` starts one at every boot, `systemctl status` shows how it is doing; its output goes to
`/var/log/<name>.log`. The computer comes with a few, such as `gps-host` ([Setting up GPS](gps.md)) and
`rednet-repeat`, and on a pocket computer `pocket-inventory` (an equipped shulker box opens with the key "Pocket
Action 1"); your own are units in `/etc/services`. `man systemctl` has the details.

## Settings
`config` shows and changes the settings of the computer's programs, kept as JSON files in `/etc`: `config list` shows
them all, `config set bash.historySize 1000` changes one, `config unset` goes back to the default. Aliases
(`alias ll='ls -la'`, kept in the setting `bash.aliases`) and the history (`~/.bash_history`) stay across reboots.
