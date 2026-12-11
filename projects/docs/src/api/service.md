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
