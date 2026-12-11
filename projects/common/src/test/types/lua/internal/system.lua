---@meta internal/system

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---The SystemAPI API allows interacting with the current computer.
---@class SystemAPI
local system = {}

---Starts a timer that will run for the specified number of seconds.
---@param time number
---@return number
function system.startTimer(time) end

---Cancels a timer previously started with startTimer.
---@param token number
function system.cancelTimer(token) end

---Sets an alarm that will fire at the specified in-game time.
---@param time number
---@return number
function system.setAlarm(time) end

---Cancels an alarm previously started with setAlarm.
---@param token number
function system.cancelAlarm(token) end

---Shuts down the computer immediately.
function system.shutdown() end

---Reboots the computer immediately.
function system.reboot() end

---Describes the environment the computer runs in: the mod and Minecraft version (e.g.
---@return string
function system.getHost() end

---Returns the ID of the computer.
---@return number
function system.getComputerID() end

---Returns the ID of the computer.
---@return number
function system.computerID() end

---Returns the label of the computer, or null if none is set.
---@return string|nil
function system.getComputerLabel() end

---Returns the label of the computer, or null if none is set.
---@return string|nil
function system.computerLabel() end

---Set the label of this computer.
---@param label? string
function system.setComputerLabel(label) end

---Returns the number of seconds that the computer has been running.
---@return number
function system.clock() end

---Returns the current time depending on the string passed in.
---@param locale? string
---@return number
function system.time(locale) end

---Returns the day depending on the locale specified.
---@param locale? string
---@return number
function system.day(locale) end

---Returns the number of milliseconds since an epoch depending on the locale.
---@param locale? string
---@return number
function system.epoch(locale) end

---Pauses execution for the given number of game ticks (1 tick = 0.05 s).
---@param ticks number
function system.sleep(ticks) end

---Yield the current task, letting other queued work run before resuming on the next tick.
function system.yield() end

return system
