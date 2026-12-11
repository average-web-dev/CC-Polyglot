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

<!-- seed -->
A service unit: `/rom/services/<name>.json` (system units) or `/etc/services/<name>.json` (own units; one with a
system unit's name overrides its fields).

- `description` (string, optional): What the service is, for `systemctl status` / `list`.
- `exec` (`string[] | string`): The program (a path, or a name on PATH) and its arguments; a string is split at spaces.
- `cwd` (string, optional): The working directory (default '/').
- `env` (`Record<string, string>`, optional): Environment variables of the service (process.env), over the shared ones.
- `restart` (`"no" | "on-failure" | "always"`, optional): When it is started again after it ended: 'no' (the default), 'on-failure' (an exit code other than 0, or a signal), 'always'.
- `restartDelay` (number, optional): Seconds before the first restart (default 1); the delay doubles with each restart in a row, up to 60.
- `restartLimit` (number, optional): Give up (state 'failed') after this many restarts in a row (default 5); a run of 10 s counts afresh.
- `after` (list of strings, optional): Units this one starts after (once they are up, if they are starting).
- `requires` (list of strings, optional): Units this one needs: they are started first, and if they fail, this one does not start.
- `type` (`"simple" | "notify"`, optional): 'simple' (the default): up once started. 'notify': up once it calls service.ready() (units `after` it wait for that), at most `startTimeout` seconds.
- `enabled` (boolean, optional): Started at boot (before the first shell).
- `startTimeout` (number, optional): Seconds a 'notify' unit (or a dependency) may take to become ready (default 5).
- `stopTimeout` (number, optional): Seconds between SIGTERM and SIGKILL when it is stopped (default 5).

## ServiceStatus {#ServiceStatus}

<!-- seed -->
A snapshot of a service (service.status(), service.list()).

- `name` (string)
- `description` (string)
- `enabled` (boolean)
- `state` (`ServiceStateName`)
- `pid` (`number | null`): The pid of its process while it runs, else null.
- `since` (`number | null`): When its current (or last) run started, in milliseconds since the epoch; null if it never ran.
- `restarts` (number): Restarts in a row (after failures or exits, by its restart policy).
- `exitCode` (`number | null`): The exit code of its last run, or null (still running, never ran, or a signal ended it).
- `signal` (`SignalName | null`): The signal that ended its last run, or null.
- `path` (string): The unit's file (the /etc one for an override).
- `source` (`"rom" | "etc"`)
- `unit` (`Readonly<Required<ServiceUnit>> & { readonly exec: readonly string[] }`): The unit with its defaults filled in.
