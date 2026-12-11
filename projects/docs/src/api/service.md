---
module: service
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# service

<!-- seed -->
Services: programs the service manager runs in the background, from units in `/rom/services` and `/etc/services`
(JSON: `name`, `exec`, `restart`, `after`, …). Their output goes to `/var/log/<name>.log`.

- `list()`, `status(name)`, `start(name)`, `stop(name)`, `restart(name)`, `reload(name)` (SIGHUP).
- `enable(name)` / `disable(name)` (start at boot), `register(unit)` / `unregister(name)`, `logs(name, lines?)`.
- `ready()` tells the manager a service has started; `on('service_state', …)` follows the states.

On GraalJS the manager runs in the OS's root process; `service` and `systemctl` send it requests as messages. In the
root process itself use `service/promises`.

## register {#register}

<!-- seed -->
Write a unit to `/etc/services/<name>.json` (enabled unless it says `enabled: false`); returns the name.

## unregister {#unregister}

<!-- seed -->
Stop a unit and delete its /etc file (system units cannot be unregistered).

## list {#list}

<!-- seed -->
Every unit (system and own) with its state.

## status {#status}

<!-- seed -->
One unit's state; throws ENOENT if there is none.

## start {#start}

<!-- seed -->
Start a unit (and the units it requires) now; returns once it runs (a 'notify' unit: once it is ready).

## stop {#stop}

<!-- seed -->
Stop a unit: SIGTERM to its process group, SIGKILL after its stop timeout; returns once it ended.

## restart {#restart}

<!-- seed -->


## reload {#reload}

<!-- seed -->
Send a running unit SIGHUP (its 'reload' listeners); throws if it has none.

## enable {#enable}

<!-- seed -->
Start the unit at boot (writes `enabled` into its /etc file).

## disable {#disable}

<!-- seed -->


## logs {#logs}

<!-- seed -->
The last `lines` lines of the unit's log (`/var/log/<name>.log`), all without `lines`.

## ready {#ready}

<!-- seed -->
In a service of type 'notify': it is up now. Does not block.

## current {#current}

<!-- seed -->
The name of the service the calling program runs as, or undefined.

## on {#on}

<!-- seed -->
In a service: 'start' (soon after it started), 'stop' (SIGTERM: the listeners run — the service waits for the
promises they return — then it ends), 'reload' (SIGHUP, `systemctl reload`).

## off {#off}

<!-- seed -->

