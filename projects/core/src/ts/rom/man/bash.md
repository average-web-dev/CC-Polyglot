# Command lines

A line is a list of pipelines separated by `;` (one after the other), `&&` (the next only if the last succeeded) or
`||` (only if it failed); `&` at the end of one runs it in the background. A pipeline is commands joined by `|`: each
one's output is the next one's input.

```
ls /rom/bin | grep e > found.txt
make && echo done || echo failed
sleep 10 &
```

## Quoting and expansion

- `'…'` keeps everything as it is; `"…"` keeps spaces but expands `$NAME`; `\` quotes the next character.
- `$NAME` and `${NAME}` are environment variables; `$?` is the last status, `$!` the last background pid, `$$` the
  shell's pid, `$1` … `$#` `$@` the arguments of a script.
- `~` is the home directory. `*`, `?` and `[abc]` match file names (a pattern without a match stays as it is).
- `NAME=value` before a command sets a variable for it only; alone it sets the shell's.

## Redirects

- `> file` writes the output to a file, `>> file` appends, `< file` reads the input from it.
- `2> file` and `2>> file` do the same for errors; `2>&1` sends errors where the output goes, `&> file` both.

## Jobs

Ctrl+C ends the program in the foreground, Ctrl+Z stops it. `jobs` lists the stopped and background jobs, `fg`
continues one in the foreground, `bg` in the background, `wait` waits for them and `kill %n` signals one. Closing
the shell (`exit`, Ctrl+D) hangs up its jobs.

## Builtins

`cd`, `pwd`, `exit`, `export`, `unset`, `env`, `alias`, `unalias`, `history`, `source` (`.`), `type`, `help`, `jobs`,
`fg`, `bg`, `wait`, `kill`, `true`, `false`. `help <name>` explains one.

## Settings

`bash.aliases` (the aliases `alias` saves), `bash.autocompleteHidden` (complete names starting with a dot) and
`motd.enabled` (the tip when a console starts): see `config list`.
