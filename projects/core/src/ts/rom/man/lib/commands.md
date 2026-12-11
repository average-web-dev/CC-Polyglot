# commands

Minecraft commands (only on command computers): `import commands from 'commands'`. Like Node's `child_process`, a
command's messages are its `stdout` and its error messages its `stderr` (every line ending with a newline).

- `exec(command)` runs a command and returns `{ stdout, stderr, affected }` (`affected`: the number of objects it
  affected). A command that fails throws an error with the code `ERR_COMMAND_FAILED` and the fields `command`,
  `stdout`, `stderr`, `status` (1, like a failed program's exit code) and `affected`. `commands/promises` has the same `exec` returning a promise.
- `spawn(command)` starts a command and returns at once, like `child_process.spawn`: `stdout` / `stderr` emit the
  command's text as one `'data'` chunk and `'end'`, then the process emits `'exit'` and `'close'` with code 0 (or 1
  when it failed); `affected` is set by then. A command runs completely within one server tick, so its output arrives
  at once.
- `list(...path)` lists the commands and what may follow a path.

| Code | Meaning |
|---|---|
| `ERR_COMMAND_FAILED` | The command ran and failed; its output is on the error |
| `ERR_COMMANDS_DISABLED` | The server disabled command blocks (`spawn` emits it as `'error'`) |

## See also

`exec`, `commands` (the programs).
