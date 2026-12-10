# system

The computer itself, the process table and the event bus: `import system from 'system'`.

## The computer

- `getComputerID()`, `getComputerLabel()`, `setComputerLabel(label?)`, `getHost()`.
- `clock()` (seconds since the computer started), `time()`, `day()`, `epoch(kind?)`.
- `gameDate()`: the world's day and time as a `Date` in UTC, day 1 being 1970-01-01. Read it with the UTC methods:
  `getUTCHours()`, `getUTCMinutes()`, `toISOString().slice(11, 16)` ("18:30"), `toUTCString()`. Computers run in UTC, so the local
  ones and `toLocaleTimeString()` (with `Intl` options such as `{ hour12: false }`) read the game clock as well.
  Its time is `epoch('ingame')` less one day (86400000 ms): that epoch counts day 1 from 1970-01-02.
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
