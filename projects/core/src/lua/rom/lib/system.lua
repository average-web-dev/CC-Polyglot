-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `system`: the computer (system.ts in Lua): the native `internal/system`, its processes, and the event bus.

local native = require("internal/system")
local bus = require("internal/events")
local kernel = require("internal/kernel")
local validators = require("internal/validators")

local system = {}

for _, name in ipairs({
    "startTimer", "cancelTimer", "setAlarm", "cancelAlarm", "shutdown", "reboot", "getComputerID", "computerID",
    "getComputerLabel", "computerLabel", "setComputerLabel", "getHost", "clock", "time", "day", "epoch", "sleep", "yield",
}) do
    system[name] = native[name]
end

--- The signals, by name, with their numbers on Linux: `process.kill(pid, Signal.SIGKILL)`.
system.Signal = {
    SIGHUP = 1, SIGINT = 2, SIGQUIT = 3, SIGKILL = 9, SIGUSR1 = 10, SIGUSR2 = 12, SIGPIPE = 13, SIGTERM = 15,
    SIGCONT = 18, SIGSTOP = 19, SIGTSTP = 20,
}

--- The world's day and time of day as a date table in UTC (`os.date("!*t")`): day 1 (`system.day()`) is 1970-01-01,
--- its time of day (`system.time()`) the UTC time.
function system.gameDate()
    return os.date("!*t", math.floor((native.epoch("ingame") - 86400000) / 1000))
end

--- The processes of the computer.
function system.processes()
    return kernel.list()
end

--- One process, or nil.
function system.process(pid)
    validators.validateInteger(pid, "pid")
    return kernel.info(pid)
end

local EVENTS = { processStart = "process_start", processEnd = "process_end" }

local function busName(event)
    validators.validateString(event, "event")
    return EVENTS[event] or event
end

function system.on(event, listener)
    local name = busName(event)
    validators.validateFunction(listener, "listener")
    bus.on(name, listener)
    return system
end

function system.once(event, listener)
    local name = busName(event)
    validators.validateFunction(listener, "listener")
    bus.once(name, listener)
    return system
end

function system.off(event, listener)
    local name = busName(event)
    validators.validateFunction(listener, "listener")
    bus.off(name, listener)
    return system
end

function system.listenerCount(event)
    return bus.listenerCount(busName(event))
end

function system.emit(event, ...)
    return bus.emit(busName(event), ...)
end

return system
