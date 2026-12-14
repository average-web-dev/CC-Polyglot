---
module: service
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# service

Services: programs the service manager keeps running in the background, as systemd does. A service is described by a
unit, a JSON file in `/rom/services` (the system's) or `/etc/services` (the computer's own): the program and its
arguments, its working directory and environment, whether and how fast it is restarted after it ended (`no`,
`on-failure`, `always`, with a delay that doubles up to a minute and a limit of restarts in a row), the units it starts
after or requires, whether it is up once started or once it says it is ready (`simple` or `notify`), whether it starts
at boot, and how long it may take to start and to stop. A service's output goes to `/var/log/<name>.log`.

The manager runs in the operating system's root process; this module and the `systemctl` program send it requests.
The module comes in a blocking and a promise flavour (`service/promises`); the root process itself uses the promise
flavour. A unit is inactive, starting, running, stopping, restarting or failed.

In Lua the waiting calls block the process; `service/async` has `start`, `stop`, `restart` and `reload` for a task.
A Lua service's `stop` listeners run one after another and may wait (in the signal's task) before it ends. Lua's
module is a client like JavaScript's: the manager stays in the root process, so the root process cannot use it.

## register {#register}

Writes a unit to `/etc/services/<name>.json`, enabled at boot unless it says otherwise, and gives its name.

## unregister {#unregister}

Stops a unit and deletes its file in `/etc/services`. The system's units cannot be unregistered.

## list {#list}

Every unit, the system's and the computer's own, with its state.

## status {#status}

The state of one unit: its state, process, restarts in a row and more. Fails with `ENOENT` when there is no such
unit.

## start {#start}

Starts a unit, and the units it requires, now. Returns once it runs (a `notify` unit: once it is ready).

## stop {#stop}

Stops a unit: SIGTERM to its process group, SIGKILL after its stop timeout. Returns once it ended.

## restart {#restart}

Stops a unit and starts it again.

## reload {#reload}

Sends a running unit SIGHUP, for its `reload` listeners. Fails when it has none.

## enable {#enable}

Makes a unit start at boot (written into its file in `/etc/services`).

## disable {#disable}

Makes a unit no longer start at boot.

## logs {#logs}

The last lines of a unit's log (all of them without a count).

## ready {#ready}

Tells the manager, from a `notify` service, that it is up now. Does not wait.

## current {#current}

The name of the service the calling program runs as, or nothing.

## on {#on}

Calls a function, in a service, when it started (`start`, soon after), when it is stopped (`stop`, on SIGTERM: the
service waits for what its listeners promise, then ends) or reloaded (`reload`, on SIGHUP).

## off {#off}

Stops calling a function that `on` added.

## ServiceUnit {#ServiceUnit}

A service's unit: what runs and how. A system unit lies in `/rom/services/<name>.json`, an own one in
`/etc/services/<name>.json`; an own unit with a system unit's name overrides the fields it sets.

- `description` (string, optional): what the service is, shown by `systemctl status` and `list`.
- `exec` (list of strings, or string): the program (a path, or a name on the program path) and its arguments; a
  string is split at spaces.
- `cwd` (string, optional): the working directory; `/` if not given.
- `env` (object of strings, optional): environment variables of the service, over the shared ones.
- `restart` (string, optional): when the service is started again after it ended: `no` (the default), `on-failure`
  (an exit code other than 0, or a signal) or `always`.
- `restartDelay` (number, optional): the seconds before the first restart; 1 if not given. The delay doubles with each
  restart in a row, up to 60.
- `restartLimit` (number, optional): how many restarts in a row before giving up (state `failed`); 5 if not given. A
  run of 10 seconds starts the count afresh.
- `after` (list of strings, optional): the units this one starts after, once they are up (if they are starting).
- `requires` (list of strings, optional): the units this one needs: they are started first, and if one fails, this one
  does not start.
- `type` (string, optional): `simple` (the default) is up once it started; `notify` is up once it reports that it is
  ready, within `startTimeout`, and the units after it wait for that.
- `enabled` (boolean, optional): start it at boot, before the first shell.
- `devices` (array of strings, optional): the kinds of computer it runs on, of `standard`, `turtle`, `pocket` and
  `command`; every kind if not given. Elsewhere it is not started at boot, and starting it fails.
- `startTimeout` (number, optional): the seconds a `notify` unit (or one it needs) may take to become ready; 5 if not
  given.
- `stopTimeout` (number, optional): the seconds between `SIGTERM` and `SIGKILL` when it is stopped; 5 if not given.

## ServiceStatus {#ServiceStatus}

A service, as `status` and `list` report it at the time of the call.

- `name` (string): the service's name.
- `description` (string): what it is, from its unit.
- `enabled` (boolean): whether it starts at boot.
- `state` (string): `inactive`, `starting`, `running`, `stopping`, `restarting` or `failed`.
- `pid` (number, or nothing): the process id while it runs; nothing otherwise.
- `since` (number, or nothing): when its current (or last) run started, in milliseconds since the epoch; nothing if it
  never ran.
- `restarts` (number): its restarts in a row, after it failed or ended, by its restart policy.
- `exitCode` (number, or nothing): the exit code of its last run; nothing while it runs, if it never ran, or if a
  signal ended it.
- `signal` (string, or nothing): the signal that ended its last run, such as `SIGTERM`; nothing otherwise.
- `path` (string): the unit's file (the one in `/etc` for an override).
- `source` (string): where the unit comes from: `rom` or `etc`.
- `unit` (service unit): the unit, with the defaults filled in and `exec` as a list.
