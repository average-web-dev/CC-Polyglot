# system

The computer itself, the process table and the event bus: `import system from 'system'`.

## The computer

- `getComputerID()`, `getComputerLabel()`, `setComputerLabel(label?)`, `getHost()`.
- `clock()` (seconds since the computer started), `time()`, `day()`, `epoch(kind?)`, `formatTime(time?, twentyFour?)`.
- `sleep(ticks)` blocks the program; `startTimer`, `setAlarm` and their `cancel…` functions queue events.
- `shutdown()`, `reboot()`.

## Processes and signals

- `processes()` and `process(pid)`: `{ pid, ppid, pgid, sid, argv, cwd, tty, startTime, state, service }`.
- `Signal`: `SIGHUP` 1, `SIGINT` 2, `SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10, `SIGUSR2` 12, `SIGPIPE` 13, `SIGTERM` 15,
  `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20, for `process.kill(pid, signal)`.

## Events

- `on(event, listener)`, `once`, `off`, `listenerCount(event)`.
- `emit(name, ...args)` delivers a script-defined event at once (the native ones cannot be emitted).
- `'processStart'` / `'processEnd'` report programs starting and ending.

## See also

`process`, `ps`, `kill`, `time`, `id`, `label`.
