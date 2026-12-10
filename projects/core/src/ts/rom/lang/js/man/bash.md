# Command lines

A line is a list of pipelines separated by `;` (one after the other), `&&` (the next only if the last succeeded) or
`||` (only if it failed); `&` at the end of one runs it in the background. A pipeline is commands joined by `|`: each
one's output is the next one's input.

```
ls /rom/lang/js/bin | grep e > found.txt
make && echo done || echo failed
sleep 10 &
```

## Quoting and expansion

- `'…'` keeps everything as it is; `"…"` keeps spaces but expands `$NAME`; `\` quotes the next character.
- `$NAME` and `${NAME}` are environment variables; `$?` is the last status, `$!` the last background pid, `$$` the
  shell's pid, `$0` the script's name, `$1` … `$#` `$@` its arguments (`"$@"`: each one a word of its own).
- `~` is the home directory. `*`, `?` and `[abc]` match file names (a pattern without a match stays as it is).
- `NAME=value` before a command sets a variable for it only; alone it sets the shell's. The value is not split into
  words or matched against file names (`X=*.txt` keeps the pattern).
- An alias replaces a command's first word with its text, which may hold `|`, `;`, `&&`, … (`alias lg='ls | grep'`).

## Scripts

`bash script.sh a b` runs a file line by line with `$0` = `script.sh`, `$1` = `a`, … (options after the file's name
are its own); `source file` (`.`) runs it in this shell. A line ending in `\` continues on the next one, and so does
a quote left open. `bash -c 'line' name a b` runs one line with `$0` = `name`, `$1` = `a`.

## Redirects

- `> file` writes the output to a file, `>> file` appends, `< file` reads the input from it.
- `2> file` and `2>> file` do the same for errors; `2>&1` sends errors where the output goes, `&> file` both.

## Jobs

Ctrl+C ends the program in the foreground, Ctrl+Z stops it. `jobs` lists the stopped and background jobs, `fg`
continues one in the foreground, `bg` in the background, `wait` waits for them and `kill %n` signals one. Closing
the shell (`exit`, Ctrl+D) hangs up its jobs. A list run in the background (`a && b &`) is one job, a subshell; a
script's `&` jobs belong to the script (`wait` there waits for them, `kill %n` signals their programs). `wait` does not
wait for a stopped job (status 148).

Not supported yet: `if` / `for` / `while`, functions, `$(…)`, here documents, and multi-line input at the prompt.
A command line run by `child_process.exec` ends only when the jobs it started in the background have ended.

## History

Up and Down browse the commands typed before; `history` lists them. Each command is added to `$HISTFILE` (default
`~/.bash_history`; empty: none) as soon as it is entered, so the history survives a reboot, and shells on other
consoles add to the same file without overwriting each other's lines: a shell sees the others' commands when it
starts, or after `history -r`. As with Bash's `HISTCONTROL=ignoreboth`, a command starting with a space and the same
command twice in a row are left out. `history -c` forgets the shell's history, `history -w` replaces the file with it
(`history -cw` empties both).

## Builtins

`cd`, `pwd`, `exit`, `export`, `unset`, `alias`, `unalias`, `history`, `source` (`.`), `type`, `help`, `jobs`,
`fg`, `bg`, `wait`, `kill`, `true`, `false`. `help <name>` explains one.

## Settings

`bash.aliases` (the aliases `alias` saves), `bash.autocompleteHidden` (complete names starting with a dot),
`bash.historySize` (how many commands a shell remembers, default 500), `bash.historyFileSize` (how many the history
file keeps, cut back once it is 25 % over, default 500) and `motd.enabled` (the tip when a console starts): see
`config list`.
