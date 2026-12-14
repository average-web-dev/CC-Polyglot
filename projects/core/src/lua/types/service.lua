-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta service

---Programs as systemd-like services: units in `/rom/services` and `/etc/services` (JSON, the same files as
---JavaScript's), kept running by the service manager in the OS's root process; this module asks it. `start`, `stop`,
---`restart`, `reload`, `status` and `list` block the process until the manager answered (`service/async` waits in a
---task instead).
---@class ServiceModule
local service = {}

---A service unit: what runs and how.
---@class ServiceUnit
---@field description? string What the service is, for `systemctl status` / `list`.
---@field exec string[]|string The program (a path, or a name on PATH) and its arguments; a string is split at spaces.
---@field cwd? string The working directory (default "/").
---@field env? table<string, string> Environment variables of the service, over the shared ones.
---@field restart? "no"|"on-failure"|"always" When it is started again after it ended (default "no").
---@field restartDelay? number Seconds before the first restart (default 1); doubles with each restart in a row, up to 60.
---@field restartLimit? integer Give up (state "failed") after this many restarts in a row (default 5).
---@field after? string[] Units this one starts after.
---@field requires? string[] Units this one needs: started first; if one fails, this one does not start.
---@field type? "simple"|"notify" "notify": up once it calls `service.ready()`, within `startTimeout`.
---@field enabled? boolean Started at boot.
---@field devices? ("standard"|"turtle"|"pocket"|"command")[] The kinds of computer it runs on (default: every kind).
---@field startTimeout? number Seconds a "notify" unit may take to become ready (default 5).
---@field stopTimeout? number Seconds between SIGTERM and SIGKILL when it is stopped (default 5).

---A service, as `status` and `list` report it.
---@class ServiceStatus
---@field name string
---@field description string
---@field enabled boolean
---@field state "inactive"|"starting"|"running"|"stopping"|"restarting"|"failed"
---@field pid integer|nil The pid of its process while it runs.
---@field since number|nil When its current (or last) run started, in milliseconds since the epoch.
---@field restarts integer Restarts in a row.
---@field exitCode integer|nil The exit code of its last run (nil while it runs, if it never ran or a signal ended it).
---@field signal string|nil The signal that ended its last run.
---@field path string The unit's file (the /etc one for an override).
---@field source "rom"|"etc"
---@field unit ServiceUnit The unit with its defaults filled in (`exec` a list).

---Write a unit to `/etc/services/<name>.json` (enabled unless it says `enabled = false`); returns the name. Raises if
---a field is not valid.
---@param unit ServiceUnit|{ name: string } The unit, with its `name` (the file's).
---@return string
function service.register(unit) end

---Stop a unit and delete its /etc file (system units cannot be unregistered).
---@param name string
function service.unregister(name) end

---Every unit (system and own) with its state.
---@return ServiceStatus[]
function service.list() end

---One unit's state; raises ENOENT if there is none.
---@param name string
---@return ServiceStatus
function service.status(name) end

---Start a unit (and the units it requires) now; returns once it runs (a "notify" unit: once it is ready).
---@param name string
function service.start(name) end

---Stop a unit: SIGTERM to its process group, SIGKILL after its stop timeout; returns once it ended.
---@param name string
function service.stop(name) end

---Stop and start a unit.
---@param name string
function service.restart(name) end

---Send a running unit SIGHUP (its "reload" listeners); raises if it has none.
---@param name string
function service.reload(name) end

---Start the unit at boot (writes `enabled` into its /etc file).
---@param name string
function service.enable(name) end

---Do not start the unit at boot.
---@param name string
function service.disable(name) end

---The last `lines` lines of the unit's log (`/var/log/<name>.log`), all without `lines`.
---@param name string
---@param lines? integer
---@return string[]
function service.logs(name, lines) end

---In a service of type "notify": it is up now. Does not block.
function service.ready() end

---The name of the service the calling program runs as, or nil.
---@return string|nil
function service.current() end

---In a service: "start" (soon after it started), "stop" (SIGTERM: the listeners run one after another, and may wait,
---then the program ends), "reload" (SIGHUP, `systemctl reload`).
---@param event "start"|"stop"|"reload"
---@param listener fun()
---@return ServiceModule
function service.on(event, listener) end

---@param event "start"|"stop"|"reload"
---@param listener fun()
---@return ServiceModule
function service.off(event, listener) end

return service
