# service

Services: programs the service manager runs in the background, from units in `/rom/services` and `/etc/services`
(JSON: `name`, `exec`, `restart`, `after`, …). Their output goes to `/var/log/<name>.log`.

- `list()`, `status(name)`, `start(name)`, `stop(name)`, `restart(name)`, `reload(name)` (SIGHUP).
- `enable(name)` / `disable(name)` (start at boot), `register(unit)` / `unregister(name)`, `logs(name, lines?)`.
- `ready()` tells the manager a service has started; `on('service_state', …)` follows the states.

On GraalJS the manager runs in the OS's root process; `service` and `systemctl` send it requests as messages. In the
root process itself use `service/promises`.

## See also

`systemctl`.
