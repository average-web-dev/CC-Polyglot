<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 5. Running as a service
So far the program runs in the shell, until you end it or the computer stops. A **service** is a program that the
computer runs in the background, starts with every boot, and starts again when it fails. The program needs no change
for that:

```sh
systemctl enable ./furnaced.js --restart=on-failure --now
systemctl status furnaced
systemctl stop furnaced
systemctl start furnaced
```

`systemctl enable` writes a unit, `/etc/services/furnaced.json`, which says what to run and how. It looks like this
(with the program's full path):

```json
{
    "enabled": true,
    "exec": ["/furnaced.js"],
    "restart": "on-failure"
}
```

`enabled` starts it with every boot, `--now` starts it at once too. `restart: "on-failure"` starts it again after an
uncaught error (after one second, then longer and longer if it keeps failing). `systemctl status furnaced` shows
whether it runs, since when, and the last lines of its output.

## Where the output goes
A service has no screen of its own: what it prints goes to the log `/var/log/furnaced.log`. `less /var/log/furnaced.log`
or `tail /var/log/furnaced.log` show it, and `systemctl status` shows the last lines. The monitor of step 4 is the
service's screen.

## Stopping
`systemctl stop furnaced` ends the service: it gets the signal `SIGTERM`, and `process.on('SIGTERM', …)` could save
something first. `systemctl disable furnaced` no longer starts it with the computer.

## What you learnt
- A [service](../../programs/systemctl) is a program the computer runs in the background and starts again.
- Its output goes to `/var/log/<name>.log`.

Next: [settings that change](config).
